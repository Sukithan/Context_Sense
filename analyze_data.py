#!/usr/bin/env python3
"""
ContextSense - offline analysis (CS4473 Option C).

Reports, per requested sampling rate (6.25 Hz native low rate vs 50 Hz high rate; also backward-compatible
with legacy 5 Hz pilot logs):
  * overall accuracy, per-class accuracy (recall), UNKNOWN predictions
  * confusion matrix (true 4 classes x predicted 4 classes + Unknown column)
  * requested / delivered / processed sampling rate (from raw hardware timestamps)
  * 24-slot matrix completeness & variation across repeated trials
  * parity check between stored Kotlin app predictions and rule_classifier.py (pilot-v7)

Usage:
    python analyze_data.py --results window_results.csv --raw sensor_raw.csv --summary trials_summary.csv
"""

import os
import argparse
import numpy as np
import pandas as pd

CONTEXTS = ["Desk", "Hand Walking", "Pocket Walking", "Moving Bus"]
PRED_LABELS = CONTEXTS + ["Unknown"]
FEATURE_COLS = [
    "motion_variance", "orientation_stability", "dominant_frequency", "periodicity",
    "peak_count", "vertical_ratio", "mean_az", "mean_lux", "effective_fs", "sample_count"
]


def rate_hz(ts_ns):
    ts = np.sort(np.asarray(ts_ns, dtype="int64"))
    if len(ts) < 2 or ts[-1] == ts[0]:
        return float("nan")
    return (len(ts) - 1) * 1e9 / (ts[-1] - ts[0])


def normalize_rate_bucket(r):
    """Maps low-rate requests (6.25 Hz, or legacy 5 Hz pilot runs) to 6.25 vs 50.0 when appropriate."""
    val = float(r)
    if abs(val - 5.0) < 0.1:
        return 5.0
    if val <= 10.0:
        return 6.25
    return 50.0


def format_rate(r):
    val = float(r)
    return f"{int(round(val))}" if abs(val - round(val)) < 0.01 else f"{val:.2f}"


def trial_rates(raw):
    """Per trial: requested, delivered (all hardware events), processed (used_for_window == 1)."""
    rows = []
    has_used = "used_for_window" in raw.columns
    for tid, g in raw.groupby("trial_id", sort=False):
        delivered = rate_hz(g["timestamp_ns"])
        if has_used:
            used = g[g["used_for_window"] == 1]
            processed = rate_hz(used["timestamp_ns"])
            n_used = len(used)
        else:
            processed, n_used = float("nan"), np.nan
        req_val = normalize_rate_bucket(g["requested_rate_hz"].iloc[0])
        rows.append(dict(
            trial_id=tid,
            requested_hz=req_val,
            delivered_events=len(g),
            processed_events=n_used,
            delivered_hz=delivered,
            processed_hz=processed
        ))
    t = pd.DataFrame(rows)
    if len(t):
        t["contaminated"] = t.processed_hz.notna() & (t.delivered_hz > 1.25 * t.processed_hz)
        if not has_used:
            t["note"] = "legacy raw CSV: delivered==recorded; no used_for_window column"
    return t


def print_rates(raw):
    print("=" * 78)
    print("1. SAMPLING RATES per trial (requested vs delivered vs processed)")
    print("=" * 78)
    if raw is None or raw.empty:
        print("No raw sensor data supplied.")
        return None
    t = trial_rates(raw)
    show = t.copy()
    for c in ("delivered_hz", "processed_hz"):
        show[c] = show[c].round(2)
    print(show.to_string(index=False))
    print("\nPer requested rate (mean over trials):")
    print(t.groupby("requested_hz")[["delivered_hz", "processed_hz"]].mean().round(2).to_string())
    bad = t[t.get("contaminated", False) == True]
    if len(bad):
        print("\nWARNING rate-contaminated trials (delivered > 1.25 x processed): " + ", ".join(bad.trial_id))
        print("         Android SensorService delivered a higher rate (e.g. 50 Hz OS burst); RateGuard paced it.")
    return t


def confusion(df):
    return pd.crosstab(df["actual_context"], df["predicted_context"]).reindex(
        index=CONTEXTS, columns=PRED_LABELS, fill_value=0
    )


def report_rate(df, rate, rates_tbl, save_prefix):
    sub = df[df["rate_bucket"] == rate]
    rate_str = format_rate(rate)
    print("\n" + "=" * 78)
    print(f"REQUESTED {rate_str} Hz  ({len(sub)} windows)")
    print("=" * 78)
    if sub.empty:
        print("No data.")
        return None
    if rates_tbl is not None and len(rates_tbl):
        r = rates_tbl[rates_tbl.requested_hz == rate]
        if len(r):
            print(f"Requested {rate_str} Hz | delivered {r.delivered_hz.mean():.2f} Hz | "
                  f"processed {r.processed_hz.mean():.2f} Hz (mean over {len(r)} trials)")
    correct = (sub.actual_context == sub.predicted_context).sum()
    print(f"Overall accuracy: {100 * correct / len(sub):.2f}% ({correct}/{len(sub)})")
    unk = (sub.predicted_context == "Unknown").sum()
    print(f"UNKNOWN predictions: {unk} ({100 * unk / len(sub):.1f}% of windows; counted as incorrect)")

    cm = confusion(sub)
    print("\nConfusion matrix (rows = true, columns = predicted):")
    print(cm.to_string())

    print("\nPer-class accuracy (recall):")
    for c in CONTEXTS:
        n = int(cm.loc[c].sum())
        if n == 0:
            print(f"  {c:15s} n/a (no windows recorded)")
        else:
            print(f"  {c:15s} {100 * cm.loc[c, c] / n:6.2f}%  ({cm.loc[c, c]}/{n}, Unknown={cm.loc[c, 'Unknown']})")

    print("\nVariation across repeated trials (accuracy % per trial):")
    per_trial = sub.assign(ok=(sub.actual_context == sub.predicted_context)).groupby(
        ["actual_context", "trial_id"]
    ).ok.mean().mul(100)
    for c in CONTEXTS:
        if c in per_trial.index.get_level_values(0):
            v = per_trial.loc[c]
            sd = v.std(ddof=1) if len(v) > 1 else float("nan")
            print(f"  {c:15s} trials={len(v)} values={[round(x, 1) for x in v.tolist()]} std={sd:.2f}")

    try:
        import matplotlib
        matplotlib.use("Agg")
        import matplotlib.pyplot as plt
        import seaborn as sns
        plt.figure(figsize=(8, 5.5))
        sns.heatmap(cm, annot=True, fmt="d", cmap="Blues", cbar=False)
        plt.title(f"Confusion matrix - {rate_str} Hz (N={len(sub)})")
        plt.xlabel("Predicted")
        plt.ylabel("True")
        plt.tight_layout()
        safe_tag = rate_str.replace(".", "_")
        out = f"{save_prefix}_{safe_tag}Hz.png"
        plt.savefig(out, dpi=200)
        plt.close()
        print(f"Saved {out}")
    except Exception as e:
        print(f"(plot skipped: {e})")
    return 100 * correct / len(sub)


def parity_check(df):
    print("\n" + "=" * 78)
    print("PARITY: Python rule mirror vs predictions stored by the Kotlin app")
    print("=" * 78)
    missing = [c for c in FEATURE_COLS if c not in df.columns]
    if missing:
        print("Export missing columns: " + ", ".join(missing))
        return
    from rule_classifier import classify, RULES_VERSION
    py = df.apply(
        lambda r: classify(
            r.motion_variance, r.orientation_stability, r.dominant_frequency,
            r.periodicity, r.peak_count, r.vertical_ratio, r.mean_az,
            None if pd.isna(r.mean_lux) else r.mean_lux,
            r.effective_fs, r.sample_count
        ),
        axis=1
    )
    diff = (py != df["predicted_context"]).sum()
    print(f"Windows: {len(df)}  rules_version(python)={RULES_VERSION}  differing predictions: {diff}")
    if "rules_version" in df.columns:
        file_vers = sorted(df.rules_version.astype(str).unique())
        print("rules_version in file:", file_vers)
        if file_vers != [RULES_VERSION]:
            print(f"NOTE: CSV was recorded with {file_vers}; re-classified accuracy under {RULES_VERSION}: "
                  f"{100 * (py == df['actual_context']).mean():.2f}%")


def infer_rate_from_trial_id(tid):
    s = str(tid).upper()
    if "50HZ" in s:
        return 50.0
    if "6_25HZ" in s or "6.25HZ" in s:
        return 6.25
    return 5.0


def main():
    ap = argparse.ArgumentParser(description="Analyze ContextSense experiment data")
    ap.add_argument("--results", default="window_results.csv")
    ap.add_argument("--raw", default="sensor_raw.csv")
    ap.add_argument("--summary", default="trials_summary.csv")
    ap.add_argument("--prefix", default="cm")
    args = ap.parse_args()

    from rule_classifier import RULES_VERSION
    print("=" * 78)
    print("ContextSense offline analysis (Samsung Galaxy A25 — 6.25 Hz vs 50 Hz)")
    print(f"Thresholds: {RULES_VERSION} (pilot-calibrated on Samsung Galaxy A25 pilot recordings).")
    print("=" * 78)

    if not os.path.exists(args.results):
        print(f"File not found: {args.results}")
        return
    df = pd.read_csv(args.results)
    print(f"Loaded {len(df)} windows from {args.results}")

    if "requested_rate_hz" not in df.columns:
        if os.path.exists(args.summary):
            s = pd.read_csv(args.summary)
            df["requested_rate_hz"] = df["trial_id"].map(dict(zip(s.trial_id, s.requested_rate_hz)))
        else:
            df["requested_rate_hz"] = df["trial_id"].apply(infer_rate_from_trial_id)

    df["rate_bucket"] = df["requested_rate_hz"].apply(normalize_rate_bucket)

    raw = pd.read_csv(args.raw) if os.path.exists(args.raw) else None
    rates_tbl = print_rates(raw)

    n_trials = df.trial_id.nunique()
    if n_trials != 24:
        print(f"\nNOTE: dataset contains {n_trials} trials ({len(df)} windows); final plan expects 24 trials (480 windows).")

    parity_check(df)

    present_rates = sorted(df["rate_bucket"].unique())
    if not present_rates:
        present_rates = [6.25, 50.0]
    accs = {r: report_rate(df, r, rates_tbl, args.prefix) for r in present_rates}

    print("\n" + "=" * 78)
    print("SAMPLING-RATE COMPARISON (overall accuracy, Unknown counted as wrong)")
    print("=" * 78)
    for r in present_rates:
        val = "n/a" if accs[r] is None else f"{accs[r]:.2f}%"
        print(f"  {format_rate(r):>5s} Hz requested : {val}")
    low_key = 6.25 if 6.25 in accs else (5.0 if 5.0 in accs else None)
    if low_key is not None and 50.0 in accs and accs[low_key] is not None and accs[50.0] is not None:
        print(f"  Difference (50 - {format_rate(low_key)}): {accs[50.0] - accs[low_key]:+.2f} percentage points")


if __name__ == "__main__":
    main()

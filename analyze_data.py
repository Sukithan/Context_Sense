#!/usr/bin/env python3
"""
ContextSense - offline analysis (CS4473 Option C).

Reports, per requested sampling rate:
  * overall accuracy, per-class accuracy (recall), UNKNOWN predictions
  * confusion matrix (true 4 classes x predicted 4 classes + Unknown column)
  * requested / delivered / processed sampling rate (from raw hardware timestamps)
  * variation across repeated trials
and optionally re-runs the Python rule mirror on the saved WindowFeatures to prove it matches
the predictions the Kotlin app stored (parity).

IMPORTANT: this script never changes thresholds. Thresholds are pilot-calibrated and were NOT
independently validated; Moving Bus thresholds are uncalibrated placeholders.

Usage:
    python analyze_data.py --results window_results.csv --raw sensor_raw.csv
"""

import os
import argparse
import numpy as np
import pandas as pd

CONTEXTS = ["Desk", "Hand Walking", "Pocket Walking", "Moving Bus"]
PRED_LABELS = CONTEXTS + ["Unknown"]
FEATURE_COLS = ["motion_variance", "orientation_stability", "dominant_frequency", "periodicity",
                "peak_count", "vertical_ratio", "mean_lux", "effective_fs", "sample_count"]


def rate_hz(ts_ns):
    ts = np.sort(np.asarray(ts_ns, dtype="int64"))
    if len(ts) < 2 or ts[-1] == ts[0]:
        return float("nan")
    return (len(ts) - 1) * 1e9 / (ts[-1] - ts[0])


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
        else:  # legacy export: dropped events were not saved, only one rate is knowable
            processed, n_used = float("nan"), np.nan
        rows.append(dict(trial_id=tid, requested_hz=int(g["requested_rate_hz"].iloc[0]),
                         delivered_events=len(g), processed_events=n_used,
                         delivered_hz=delivered, processed_hz=processed))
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
    if "used_for_window" not in raw.columns:
        print("\nNOTE: legacy raw CSV (no used_for_window). Dropped events were not preserved, so only the "
              "recorded rate is known and it is NOT a verified delivered rate.")
    print("\nPer requested rate (mean over trials):")
    print(t.groupby("requested_hz")[["delivered_hz", "processed_hz"]].mean().round(2).to_string())
    bad = t[t.get("contaminated", False) == True]
    if len(bad):
        print("\nWARNING rate-contaminated trials (delivered > 1.25 x processed): " + ", ".join(bad.trial_id))
        print("         Hardware delivered a higher rate than requested; re-record or report separately.")
    return t


def confusion(df):
    cm = pd.crosstab(df["actual_context"], df["predicted_context"]).reindex(
        index=CONTEXTS, columns=PRED_LABELS, fill_value=0)
    return cm


def report_rate(df, rate, rates_tbl, save_prefix):
    sub = df[df["requested_rate_hz"] == rate]
    print("\n" + "=" * 78)
    print(f"REQUESTED {rate} Hz  ({len(sub)} windows)")
    print("=" * 78)
    if sub.empty:
        print("No data.")
        return None
    if rates_tbl is not None and len(rates_tbl):
        r = rates_tbl[rates_tbl.requested_hz == rate]
        print(f"Requested {rate} Hz | delivered {r.delivered_hz.mean():.2f} Hz | "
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
        ["actual_context", "trial_id"]).ok.mean().mul(100)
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
        plt.title(f"Confusion matrix - requested {rate} Hz (N={len(sub)})")
        plt.xlabel("Predicted"); plt.ylabel("True")
        plt.tight_layout()
        out = f"{save_prefix}_{rate}Hz.png"
        plt.savefig(out, dpi=200); plt.close()
        print(f"Saved {out}")
    except Exception as e:  # plotting is optional
        print(f"(plot skipped: {e})")
    return 100 * correct / len(sub)


def parity_check(df):
    print("\n" + "=" * 78)
    print("PARITY: Python rule mirror vs predictions stored by the Kotlin app")
    print("=" * 78)
    missing = [c for c in FEATURE_COLS if c not in df.columns]
    if missing:
        print("Legacy export without full WindowFeatures (missing: " + ", ".join(missing) + ").")
        print("Cannot re-run rules exactly; predictions in this file come from the OLD classifier.")
        return
    from rule_classifier import classify, RULES_VERSION
    py = df.apply(lambda r: classify(r.motion_variance, r.orientation_stability, r.dominant_frequency,
                                     r.periodicity, r.peak_count, r.vertical_ratio,
                                     None if pd.isna(r.mean_lux) else r.mean_lux,
                                     r.effective_fs, r.sample_count), axis=1)
    diff = (py != df["predicted_context"]).sum()
    print(f"Windows: {len(df)}  rules_version(python)={RULES_VERSION}  differing predictions: {diff}")
    if "rules_version" in df.columns:
        print("rules_version in file:", sorted(df.rules_version.astype(str).unique()))


def main():
    ap = argparse.ArgumentParser(description="Analyze ContextSense experiment data")
    ap.add_argument("--results", default="window_results.csv")
    ap.add_argument("--raw", default="sensor_raw.csv")
    ap.add_argument("--summary", default="trials_summary.csv")
    ap.add_argument("--prefix", default="cm")
    args = ap.parse_args()

    print("=" * 78)
    print("ContextSense offline analysis")
    print("Thresholds: pilot-calibrated, NOT independently validated. Moving Bus: uncalibrated")
    print("placeholders - do not claim bus recognition is validated without real bus pilot data.")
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
            df["requested_rate_hz"] = df["trial_id"].apply(lambda t: 50 if "50HZ" in str(t) else 5)

    raw = pd.read_csv(args.raw) if os.path.exists(args.raw) else None
    rates_tbl = print_rates(raw)

    contexts_present = set(df.actual_context.unique())
    if "Moving Bus" not in contexts_present:
        print("\nNOTE: no Moving Bus windows in this dataset - Moving Bus recognition is NOT evaluated.")
    n_trials = df.trial_id.nunique()
    if n_trials < 24:
        print(f"NOTE: only {n_trials} of the planned 24 trials ({len(df)} of 480 windows) are present.")

    parity_check(df)

    accs = {r: report_rate(df, r, rates_tbl, args.prefix) for r in (5, 50)}
    print("\n" + "=" * 78)
    print("SAMPLING-RATE COMPARISON (overall accuracy, Unknown counted as wrong)")
    print("=" * 78)
    f = lambda a: "n/a" if a is None else f"{a:.2f}%"
    print(f"  5 Hz requested : {f(accs[5])}")
    print(f"  50 Hz requested: {f(accs[50])}")
    if accs[5] is not None and accs[50] is not None:
        print(f"  Difference (50 - 5): {accs[50] - accs[5]:+.2f} points")
    print("Accuracies from thresholds calibrated on pilot data are not independent validation.")


if __name__ == "__main__":
    main()

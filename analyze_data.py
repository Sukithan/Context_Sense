#!/usr/bin/env python3
"""
ContextSense - Offline Data Analysis & Confusion Matrix Generator
Course: CS4473 Mobile Computing (Continuous Assessment 2 - Option C)
Target Dataset: 480 windows (4 contexts x 2 sampling rates x 3 repetitions x 20 windows)

Usage:
    python analyze_data.py
    python analyze_data.py --results window_results.csv --raw sensor_raw.csv
"""

import os
import argparse
import numpy as np
import pandas as pd
import matplotlib.pyplot as plt
import seaborn as sns
from sklearn.metrics import confusion_matrix, classification_report

CONTEXTS = ["Desk", "Hand Walking", "Pocket Walking", "Moving Bus"]

def analyze_sampling_rate(raw_df):
    print("=" * 70)
    print("1. HARDWARE SENSOR SAMPLING RATE ANALYSIS (Actual vs. Requested)")
    print("=" * 70)

    if raw_df is None or raw_df.empty:
        print("Raw sensor data not provided or empty.")
        return

    rates = raw_df["requested_rate_hz"].unique()
    for rate in sorted(rates):
        subset = raw_df[raw_df["requested_rate_hz"] == rate].sort_values("timestamp_ns")
        deltas_ns = subset["timestamp_ns"].diff().dropna()
        # Filter out inter-trial gaps (> 1 second)
        deltas_ms = deltas_ns[deltas_ns < 1_000_000_000] / 1_000_000.0

        if len(deltas_ms) == 0:
            continue

        mean_delta_ms = deltas_ms.mean()
        std_delta_ms = deltas_ms.std()
        actual_hz = 1000.0 / mean_delta_ms if mean_delta_ms > 0 else 0

        expected_delta_ms = 200.0 if rate == 5 else 20.0

        print(f"Requested Rate: {rate} Hz (Target period: {expected_delta_ms:.1f} ms)")
        print(f"  • Actual Mean Period: {mean_delta_ms:.2f} ms (+/- {std_delta_ms:.2f} ms std dev)")
        print(f"  • Actual Achieved Rate: {actual_hz:.2f} Hz")
        print(f"  • Deviation / Jitter: {abs(actual_hz - rate):.2f} Hz")
        print("-" * 50)

def generate_confusion_matrix(df, rate_hz, output_prefix="cm"):
    subset = df[df["requested_rate_hz"] == rate_hz] if "requested_rate_hz" in df.columns else df
    if subset.empty:
        print(f"No data available for {rate_hz} Hz.")
        return

    y_true = subset["actual_context"].tolist()
    y_pred = subset["predicted_context"].tolist()

    total_samples = len(y_true)
    correct_samples = sum(1 for t, p in zip(y_true, y_pred) if t == p)
    accuracy = (correct_samples / total_samples) * 100.0 if total_samples > 0 else 0.0

    print(f"\n======================================================================")
    print(f"EVALUATION RESULTS FOR {rate_hz} Hz ({total_samples} Windows)")
    print(f"Overall Accuracy: {accuracy:.2f}% ({correct_samples}/{total_samples} correct)")
    print("=" * 70)

    # Classification report
    print(classification_report(y_true, y_pred, labels=CONTEXTS, zero_division=0))

    # Confusion matrix
    cm = confusion_matrix(y_true, y_pred, labels=CONTEXTS)

    # Plot
    plt.figure(figsize=(7, 6))
    sns.heatmap(
        cm,
        annot=True,
        fmt="d",
        cmap="Blues",
        xticklabels=CONTEXTS,
        yticklabels=CONTEXTS,
        cbar=False,
        annot_kws={"size": 14, "weight": "bold"}
    )
    plt.title(f"ContextSense Confusion Matrix - {rate_hz} Hz\n(Accuracy: {accuracy:.1f}%, N={total_samples})", fontsize=13, weight="bold")
    plt.xlabel("Predicted Context", fontsize=11, weight="bold")
    plt.ylabel("Ground Truth Context", fontsize=11, weight="bold")
    plt.tight_layout()
    output_filename = f"{output_prefix}_{rate_hz}Hz.png"
    plt.savefig(output_filename, dpi=300)
    plt.close()
    print(f"Saved confusion matrix figure: {output_filename}")

    return accuracy, cm

def main():
    parser = argparse.ArgumentParser(description="Analyze ContextSense Experiment Data")
    parser.add_argument("--results", default="window_results.csv", help="Path to window_results.csv")
    parser.add_argument("--raw", default="sensor_raw.csv", help="Path to sensor_raw.csv")
    parser.add_argument("--summary", default="trials_summary.csv", help="Path to trials_summary.csv")
    args = parser.parse_args()

    print("=" * 70)
    print("CS4473 Mobile Computing - ContextSense Offline Analysis Engine")
    print("=" * 70)

    if not os.path.exists(args.results):
        print(f"File not found: {args.results}")
        print("Please export the CSV files from the ContextSense app on your device.")
        return

    df = pd.read_csv(args.results)
    print(f"Loaded {len(df)} window records from {args.results}")

    # Merge requested_rate_hz if available from trials_summary
    if os.path.exists(args.summary) and "requested_rate_hz" not in df.columns:
        summary_df = pd.read_csv(args.summary)
        rate_map = dict(zip(summary_df["trial_id"], summary_df["requested_rate_hz"]))
        df["requested_rate_hz"] = df["trial_id"].map(rate_map)
    elif "requested_rate_hz" not in df.columns:
        # Extract from trial_id naming convention (e.g., T_DESK_50HZ_R1)
        df["requested_rate_hz"] = df["trial_id"].apply(lambda tid: 50 if "50HZ" in str(tid) else 5)

    # 1. Analyze raw sensor timestamps
    if os.path.exists(args.raw):
        raw_df = pd.read_csv(args.raw)
        analyze_sampling_rate(raw_df)

    # 2. Confusion Matrices for 5 Hz and 50 Hz
    acc_5hz, cm_5hz = generate_confusion_matrix(df, 5)
    acc_50hz, cm_50hz = generate_confusion_matrix(df, 50)

    # 3. Overall Rate Comparison
    print("\n" + "=" * 70)
    print("FINAL SAMPLING RATE COMPARISON SUMMARY")
    print("=" * 70)
    print(f"  • 5 Hz Requested:  Accuracy = {acc_5hz:.2f}%")
    print(f"  • 50 Hz Requested: Accuracy = {acc_50hz:.2f}%")
    print(f"  • Difference (50 Hz - 5 Hz): {acc_50hz - acc_5hz:+.2f}%")
    print("Analysis complete. Use these numbers and figures in your final 3-4 page report.")

if __name__ == "__main__":
    main()

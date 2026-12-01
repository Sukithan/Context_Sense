# ContextSense: Smartphone Context Recognition Using Raw Android Sensors

CS4473 Mobile Computing – Assignment 2 (Option C: Recognising Phone Context from Sensors)  
**Group 21:** Sukithan T. (`220625R`) & Nivedshanker K. (`220436M`)  
**Target Device:** Samsung Galaxy A25 5G (Exynos 1280, Android 16, One UI 8.5)  
**GitHub Repository:** [https://github.com/Sukithan/Context_Sense.git](https://github.com/Sukithan/Context_Sense.git)  

---

## 1. Project Overview

`ContextSense` is a 100% offline, research-focused Android application that recognises four everyday phone contexts:
1. **Desk:** Stationary flat on a desk or table (`|az| ≈ 9.8–9.97 m/s²`, `ax, ay ≈ 0`).
2. **Hand Walking:** Held in hand during active walking (supports both natural side-carry/swinging and watching the screen while walking).
3. **Pocket Walking:** Carried upright inside a trouser/jeans pocket during active walking.
4. **Moving Bus:** Seated passenger inside a moving public bus (Group 21's research twist).

The app strictly uses low-level Android platform APIs (`SensorManager`, `SensorEventListener`, `PowerManager.PARTIAL_WAKE_LOCK`, `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON`) on raw hardware sensors:
* **`Sensor.TYPE_ACCELEROMETER`** (raw `X, Y, Z` acceleration in `m/s²`)
* **`Sensor.TYPE_LIGHT`** (ambient illuminance in `lux`, on-change)

> [!NOTE]
> Per CS4473 Option C requirements, this app **does NOT use** the Google Play Services Activity Recognition API, the built-in step counter, GPS, or machine learning models. Classification runs live on-device using our deterministic rule-based threshold recogniser (`pilot-v7`) over 2.0-second non-overlapping windows.

---

## 2. Samsung Galaxy A25 Hardware Rate Discovery (`6.25 Hz` vs `50 Hz`)

Although our initial proposal nominated `5 Hz` (`200 ms`) as an example low rate, empirical testing on the physical **Samsung Galaxy A25** revealed that its sensor hub's lowest supported hardware clock divider is **`6.25 Hz` (`160,000 µs` = `160 ms`)**.
* Rather than artificially dropping every 5th sample in software to force `5.0 Hz` (which creates uneven `160 ms / 320 ms` sample spacing without saving hardware battery), the app evaluates the phone's true native **`6.25 Hz` (`160 ms`, 12–13 samples/window)** low-power hardware stream against **`50 Hz` (`20 ms`, 99–100 samples/window)**.
* `RateGuard` (`160 ms` target schedule) retains **100% of native `6.25 Hz` samples (`251 / 251` over 40s)**, while cleanly decimating by `8×` (`160 ms = 8 × 20 ms`) whenever Android `SensorService` multiplexes a `50 Hz` OS burst during movement.

---

## 3. Experimental Protocol

* **Evaluated Factors:** 4 phone contexts (`Desk`, `Hand Walking`, `Pocket Walking`, `Moving Bus`) × 2 requested sampling rates (`6.25 Hz` and `50 Hz`) with repeated physical trials (`23` valid target-context trials = **`460` labelled windows**; `28` total recorded trials = `560` windows in the cumulative log including `5` exploratory motorbike runs).
* **Per-Trial Duration:** 5-second transition countdown (discarded) + **40 seconds** of usable data (`20 windows × 2.0 seconds`), protected by `FLAG_KEEP_SCREEN_ON` and a 60s-bounded `PARTIAL_WAKE_LOCK` so Samsung's 30-second screen timeout never freezes sensor delivery.
* **Ground Truth:** Selected before each run and verified by the second group member during recording.

---

## 4. Repository Contents & Data Package

* **`app/`** — Full Android Kotlin + Jetpack Compose source code (`SensorCollector.kt`, `RateGuard.kt`, `WindowAggregator.kt`, `RuleClassifier.kt`, `ContextSenseViewModel.kt`, `CsvStorageManager.kt`, UI screens, and JUnit parity/unit tests).
* **`sensor_raw.csv`, `window_results.csv`, `trials_summary.csv`** — Exported physical dataset from the Samsung Galaxy A25 (`28` recorded trials = `560` windows, `41,060` raw sensor events; `92.17%` overall accuracy across the `23` valid target-context trials [`90.00%` at `6.25 Hz` → `93.85%` at `50 Hz`], or `77.32%` cumulative when the `5` exploratory motorbike runs are included).
* **`analyze_data.py` & `rule_classifier.py`** — Offline Python analysis script and 1:1 mirror of `RuleClassifier.kt` (`pilot-v7`), generating `cm_6_25Hz.png` and `cm_50Hz.png` and verifying `0` prediction mismatches between Kotlin and Python.
* **`AI_USAGE_LOG.md`** — Mandatory CS4473 source attribution and AI-usage log.

---

## 5. Reproducing All Tables & Confusion Matrices Offline

```bash
pip install pandas numpy matplotlib seaborn
python analyze_data.py --results window_results.csv --raw sensor_raw.csv --summary trials_summary.csv
```

Outputs produced:
* Two confusion matrix heatmaps (`cm_6_25Hz.png` and `cm_50Hz.png`).
* Overall accuracy, per-context recall, `Unknown` count, and repetition spread (mean and standard deviation).
* Requested vs. delivered vs. processed sampling rate verification from raw hardware timestamps, plus Kotlin-vs-Python parity verification (`rule_classifier.py`, `pilot-v7`).

---

## 6. Classifier Rules Summary (`rules_version = pilot-v7`)

1. **`Desk`:** `motionVariance < 0.050`, `orientationStability < 0.005`, `meanAz >= 8.80`, and `verticalRatio <= 0.25` (flat on surface; any brightness).
2. **Active Walking (`Pocket Walking` vs `Hand Walking`):** Requires rhythmic step cadence (`0.72..2.55 Hz` at `6.25 Hz`; `0.72..2.60 Hz` at `50 Hz`), `peakCount >= 1`, and `periodicity >= 0.10`:
   * **`Pocket Walking`:** Upright (`verticalRatio >= 0.88`), thigh bounce (`motionVariance >= 1.45`), leg swing (`orientationStability >= 0.030`), and pocket light consistency (`meanLux <= 30` or missing; `> 30 lux` → `Unknown`).
   * **`Hand Walking` Mode A (Side-Carry / Arm-Swing):** `verticalRatio <= 0.84`, `motionVariance >= 1.10`, and `orientationStability >= 0.015`.
   * **`Hand Walking` Mode B (Screen-Watching Walk):** `verticalRatio <= 0.55`, `motionVariance >= 0.75`, `orientationStability >= 0.0085`, `periodicity >= 0.28`, and `peakCount >= 2`.
3. **`Moving Bus`:** Seated transit vibration (`0.010 <= motionVariance <= 6.00`) with steady seated phone angle (`orientationStability < 0.035`).
4. **`Unknown`:** Ambiguous orientation slice (`0.84 < verticalRatio < 0.88`), pocketing light contradictions, or unclassified transitions.

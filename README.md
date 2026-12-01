# ContextSense: Smartphone Context Recognition Using Raw Android Sensors

CS4473 Mobile Computing – Assignment 2 (Option C: Recognising Phone Context from Sensors)  
**Group 21:** Sukithan T. (220625R) & Nivedshanker K. (220436M)  
**Target Device:** Samsung Galaxy A25 (Exynos 1280, Android 16, One UI 8.5)  

---

## 1. Project Overview

ContextSense is a 100% offline, research-focused Android application that recognises four everyday phone contexts:
1. **Desk:** Stationary flat on a desk or table ($Z \approx 9.8\text{ m/s}^2$, $X,Y \approx 0$).
2. **Hand Walking:** Held in hand during active walking.
3. **Pocket Walking:** Carried upright inside a trousers/jeans pocket during active walking.
4. **Moving Bus:** Seated passenger inside a moving public bus (our own research twist).

The app strictly uses low-level Android platform APIs (`SensorManager`, `SensorEventListener`, `PowerManager.PARTIAL_WAKE_LOCK`) on raw hardware sensors:
* **`Sensor.TYPE_ACCELEROMETER`** (raw $X, Y, Z$ acceleration in $\text{m/s}^2$)
* **`Sensor.TYPE_LIGHT`** (ambient illuminance in lux)

> [!NOTE]
> Per CS4473 Option C requirements, this app **does NOT use** the Google Play Services Activity Recognition API, the built-in step counter, GPS, or machine learning models. Classification runs live on-device using our deterministic rule-based threshold recogniser (`pilot-v5`) over 2.0-second non-overlapping windows.

---

## 2. Samsung Galaxy A25 Hardware Rate Discovery (`6.25 Hz` vs `50 Hz`)

Although our initial proposal used `5 Hz` (`200 ms`) as an example low rate, empirical testing on the physical **Samsung Galaxy A25** revealed that its sensor hub's lowest supported hardware clock divider is **`6.25 Hz` (`160,000 µs` = `160 ms`)**.
* Rather than artificially dropping every 5th sample in software to force `5.0 Hz` (which creates uneven `160 ms / 320 ms` sample spacing without saving battery), the app evaluates the phone's true native **`6.25 Hz` (`160 ms`, 12–13 samples/window)** low-power hardware stream against **`50 Hz` (`20 ms`, 100 samples/window)**.
* `RateGuard` (`160 ms` target schedule) retains **100% of native `6.25 Hz` samples (`251 / 251` over 40s)**, while cleanly decimating by $8\times$ (`160 ms = 8 × 20 ms`) if Android `SensorService` ever multiplexes a `50 Hz` OS burst during movement.

---

## 3. Experimental Protocol (24 Trials = 480 Labelled Windows)

* **Total Final Trials:** 24 trials ($4\text{ contexts} \times 2\text{ sampling rates [6.25 Hz & 50 Hz]} \times 3\text{ repetitions [R1, R2, R3]}$).
* **Per-Trial Duration:** 5-second transition countdown (discarded) + **40 seconds** of usable data ($20\text{ windows} \times 2.0\text{ seconds}$), protected by `FLAG_KEEP_SCREEN_ON` and a 60s-bounded `PARTIAL_WAKE_LOCK` so Samsung's 30-second screen timeout never freezes sensor delivery.
* **Total Usable Windows:** $24 \times 20 = \mathbf{480\text{ windows}}$ ($120\text{ windows per context}$).
* **Recording Checklist Tip:** Keep **Auto-Rotate OFF** (lock Portrait) and **Lift-to-Wake OFF** in Samsung Settings while recording `6.25 Hz` trials so One UI system services do not force `50 Hz` hardware bursts.

---

## 4. Offline Data Analysis & Confusion Matrices

Once the 24 trials are recorded and exported via **"Export CSV Files"**:

```bash
pip install pandas numpy matplotlib seaborn
python analyze_data.py --results window_results.csv --raw sensor_raw.csv --summary trials_summary.csv
```

Outputs produced:
* Two confusion matrix heatmaps (`cm_6_25Hz.png` and `cm_50Hz.png`).
* Overall accuracy, per-context recall, `Unknown` count, and repetition spread (mean & standard deviation).
* Requested vs. delivered vs. processed sampling rate verification from raw hardware timestamps, plus Kotlin-vs-Python parity verification (`rule_classifier.py`).

---

## 5. Classifier Rules Summary (`rules_version = pilot-v5`)

Thresholds in `RuleClassifier.kt` (mirrored identically in `rule_classifier.py`) were calibrated on a **separate 28-trial (560-window) pilot dataset** (`sensor_raw(2).csv`) collected on the Samsung Galaxy A25:
1. **`Desk`:** `motionVariance < 0.045`, `orientationStability < 0.005`, `meanAz >= 8.80`, and `verticalRatio <= 0.25` (flat on surface; any brightness).
2. **Active Walking (`Pocket Walking` vs `Hand Walking`):** Requires rhythmic step cadence (`0.75..2.55 Hz` at 6.25 Hz; `0.75..2.60 Hz` at 50 Hz), `peakCount >= 1`, `periodicity >= 0.10`, and active arm/leg tilt swing:
   * **`Pocket Walking`:** Upright (`verticalRatio >= 0.78`), thigh bounce (`motionVariance >= 1.50`), leg swing (`orientationStability >= 0.030`), and light consistency (`meanLux <= 30` or missing; `> 30 lux` → `Unknown`).
   * **`Hand Walking`:** Hand tilt (`verticalRatio <= 0.65`), walking bounce (`motionVariance >= 1.20`), and wrist/arm swing (`orientationStability >= 0.015`); any brightness.
3. **`Moving Bus`:** Seated transit vibration (`0.010 <= motionVariance <= 6.00`) with relatively steady seated phone angle (`orientationStability < 0.035`).
4. **`Unknown`:** Ambiguous walking orientation, extreme jolts (`> 6.00`), or unclassified transitions.

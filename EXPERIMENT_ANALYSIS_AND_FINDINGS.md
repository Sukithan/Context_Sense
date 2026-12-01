# CS4473 Mobile Computing — Pilot Data Analysis, Engineering Fixes & Viva Reference

**Project Title:** Recognising Everyday Phone Contexts Using Raw Android Sensors  
**Course:** CS4473 Mobile Computing (Assignment 2 — Option C)  
**Group:** Group 21 — Sukithan T. (`220625R`) & Nivedshanker K. (`220436M`)  
**Test Device:** Samsung Galaxy A25 (Exynos 1280, Android 16, One UI 8.5)  
**Active Classifier Version:** `pilot-v5` (Calibrated on Separate 28-Trial / 560-Window Pilot Dataset)  

---

## 1. Empirical Discoveries From Our 28-Trial Galaxy A25 Pilot Dataset (`sensor_raw(2).csv`)

Before collecting our final 24-trial (480-window) evaluation dataset, we recorded 28 real pilot trials (560 two-second windows, 40,180 raw accelerometer & light events) on the **Samsung Galaxy A25** across all four contexts (`Desk`, `Hand Walking`, `Pocket Walking`, `Moving Bus`). Inspecting the raw timestamps and sensor vectors revealed five real-world mobile computing findings:

### 1.1 Native `6.25 Hz` (`160 ms`) Hardware Floor vs. Proposed `5 Hz` (`200 ms`)
* When requesting `5 Hz` (`200,000 µs`) via `SensorManager.registerListener()`, the Samsung Galaxy A25 sensor hub **never delivered 200 ms intervals**. Its lowest physical hardware clock divider is **`6.25 Hz` (`160.1 ms` per event, 251 events per 40s)**.
* **Why native `6.25 Hz` is superior to software-dropping to `5.0 Hz`:** Dropping every 5th sample in software created artificial `160 ms / 320 ms` sample-spacing jitter (`64 ms` std-dev), caused window `effective_fs` to alternate between `4.68 Hz` and `5.11 Hz`, lowered the Nyquist ceiling to `2.50 Hz` (clipping brisk walking), and discarded 20% of samples whose battery cost was already paid by the hardware.
* **Resolution:** We updated the low-rate setting to the device's native **`6.25 Hz` (`160,000 µs`)** vs **`50 Hz` (`20,000 µs`)**. Under clean delivery, `RateGuard(160 ms)` retains **100% of samples (`251 / 251`)** with `0.04 ms` timing jitter, and because $160\text{ ms} = 8 \times 20\text{ ms}$, any `50 Hz` OS burst is decimated cleanly by an exact factor of $8$ to uniform `6.25 Hz` spacing.

### 1.2 Android OS `50 Hz` Sensor Multiplexing ("Rate Contamination")
* In 7 of 13 low-rate pilot trials during movement (`Walking` and `Moving Bus`), the hardware temporarily jumped from `160 ms` (`6.25 Hz`) to `20.02 ms` (`50 Hz`).
* **Root Cause:** Android's `SensorService` multiplexes physical sensors at the **highest rate requested by any active listener** on the device. When the phone tilted, Samsung One UI's system orientation/wake listeners (Auto-Rotate, Lift-to-Wake) requested `50 Hz` from the HAL.
* **Resolution:** Added a `250 ms` sensor teardown pause when leaving the `50 Hz` Dashboard before starting a trial, kept `RateGuard(160 ms)` active, and documented turning off Auto-Rotate & Lift-to-Wake during `6.25 Hz` trials.

### 1.3 Samsung 30-Second Screen Timeout & Sensor Freeze
* In pilot trial `T_BUS_5HZ_R2_1795598458209`, sensor delivery froze at `26.37s` (+ `5s` countdown = `31.37s`, matching Samsung's 30-second screen timeout) for `23.75s` and again for `21.67s`, stretching a 40s trial to `89s` and distorting `processed_rate_hz` to `2.32 Hz`.
* **Resolution:** Added `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON` in `LiveTrialScreen.kt` plus a 60s-bounded `PowerManager.PARTIAL_WAKE_LOCK` in `ContextSenseViewModel.kt` so neither screen timeout nor pocket proximity blanking suspends the CPU during a 40s trial.

### 1.4 Physics of `Moving Bus` vs. `Walking` (Why Speed $\neq$ Acceleration)
* An accelerometer measures **rate of change of velocity ($dv/dt$) + gravity**, *not* ground speed ($v$). A bus cruising fast has near-zero forward acceleration, with tyres and suspension cushioning road bumps, whereas slow human walking produces sharp heel-strike and limb-swing accelerations twice per second:
  * **Desk:** $\text{mean } |m - 9.81| = 0.16\text{ m/s}^2$, median `motionVariance` = `0.001`, median `orientationStability` = `0.0000`
  * **Moving Bus:** $\text{mean } |m - 9.81| = 0.74\text{ m/s}^2$, median `motionVariance` = `0.73`, median `orientationStability` = **`0.0055`** (seated steady phone angle)
  * **Hand Walking:** $\text{mean } |m - 9.81| = 1.62\text{ m/s}^2$, median `motionVariance` = `4.49`, median `orientationStability` = **`0.0276`** (wrist/arm swing)
  * **Pocket Walking:** $\text{mean } |m - 9.81| = 3.18\text{ m/s}^2$, median `motionVariance` = `16.77`, median `orientationStability` = **`0.2581`** (thigh pendulum swing)
* Under uncalibrated `pilot-v4` rules (`walkVarianceMin = 0.60`, ignoring `orientationStability`), 125 of 300 pilot bus windows were misclassified as `Hand Walking` (`47.9%` accuracy at low rate, `55.0%` at 50 Hz).

---

## 2. Calibrated `pilot-v5` Pipeline & Pilot Benchmark Verification

We resolved all feature-extraction and rule issues in `WindowAggregator.kt`, `RuleClassifier.kt`, and `rule_classifier.py`:
1. **Per-Lag Nyquist & Cadence Validation (`WindowAggregator.kt`):** Evaluates actual timestamp cadence *inside* the autocorrelation loop before picking `bestLag`, preventing above-Nyquist lags from wiping out valid walking periodicity, while searching down to `0.25s` (`~4.0 Hz`) at `50 Hz` so fast vehicle vibrations are not forced into the walking cadence band.
2. **Z-Gravity Check on `Desk`:** Requires `meanAz >= 8.80`, `verticalRatio <= 0.25`, `motionVariance < 0.045`, and `orientationStability < 0.005` so tilted phones on a smooth/stopped bus are never misclassified as `Desk`.
3. **Orientation-Stability Separation for `Walking` vs. `Moving Bus`:** Requires active limb tilt swing (`orientationStability >= 0.015` for Hand, `>= 0.030` for Pocket) alongside step cadence (`0.75–2.60 Hz`), while `Moving Bus` captures seated transit vibration (`0.010 <= motionVariance <= 6.00` with `orientationStability < 0.035`).

### Pilot Dataset Re-Verification (`pilot-v4` Before vs. `pilot-v5` After on 560 Pilot Windows)

| Context | Pilot `pilot-v4` (5 Hz Drop) | Pilot `pilot-v5` (Native 6.25 Hz) | Pilot `pilot-v4` (50 Hz) | Pilot `pilot-v5` (50 Hz) |
| :--- | :---: | :---: | :---: | :---: |
| **Desk** | 100.0% (20/20) | **100.0%** (20/20) | 100.0% (20/20) | **100.0%** (20/20) |
| **Hand Walking** | 76.7% (46/60) | **83.3%** (50/60) | 96.3% (77/80) | **93.8%** (75/80) |
| **Pocket Walking** | 57.5% (23/40) | **65.0%** (26/40)* | 100.0% (40/40) | **100.0%** (40/40) |
| **Moving Bus** | 47.9% (67/140) | **89.3%** (125/140) | 55.0% (88/160) | **95.6%** (153/160) |
| **Overall** | **60.0%** (156/260) | **85.0%** (221/260) | **75.0%** (225/300) | **96.0%** (288/300) |

*\*Note: All thresholds above were calibrated on this 28-trial pilot dataset (`sensor_raw(2).csv`). Final accuracy in the CS4473 report must be measured on a **fresh, separate 24-trial (480-window) final evaluation dataset** without altering `pilot-v5` thresholds.*

---

## 3. Final 24-Trial Collection Checklist (For Clean 480-Window Submission)

1. Install the rebuilt `Context_Sense.apk` on your Samsung Galaxy A25.
2. Open **History → Trash Icon → Delete Everything** so pilot runs are not mixed with final evaluation runs (keep `sensor_raw(2).csv` archived on PC as your Pilot Dataset).
3. In Samsung Settings, turn **Auto-Rotate OFF** (lock Portrait) and **Lift-to-Wake OFF**.
4. Record **3 repetitions (`R1`, `R2`, `R3`)** for every context at **`6.25 Hz`** and **`50 Hz`** (the Setup & Results screens now display `X / 24 slots` and auto-advance `R1 → R2 → R3`).
5. Tap **Export CSV Files** and run:
   ```bash
   python analyze_data.py --results window_results.csv --raw sensor_raw.csv --summary trials_summary.csv
   ```

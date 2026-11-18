# ContextSense: Smartphone Context Recognition Using Raw Android Sensors

CS4473 Mobile Computing – Assignment 2 (Option C: Recognising Phone Context from Sensors)  
**Group 21:** Sukithan T. (220625R) & Nivedshanker K. (220436M)  
**Target Device:** Samsung Galaxy A25 (Android 14/15/16)  

---

## 1. Project Overview

ContextSense is an offline, research-focused Android application that recognises four everyday phone contexts:
1. **Desk:** Stationary on a flat desk or table.
2. **Hand Walking:** Held in hand during active walking.
3. **Pocket Walking:** Carried inside trousers/jeans pocket during active walking.
4. **Moving Bus:** Seated passenger inside a moving public bus (our own research twist).

The app strictly uses low-level Android platform APIs (`SensorManager`, `SensorEventListener`) on raw hardware sensors:
* **`Sensor.TYPE_ACCELEROMETER`** (raw X, Y, Z acceleration)
* **`Sensor.TYPE_LIGHT`** (ambient illuminance in lux)

> [!NOTE]
> Per assignment requirements, this app **does NOT use** the Google Play Services Activity Recognition API, the built-in step counter, or machine learning models. Classification is performed live using a custom Kotlin rule-based threshold algorithm over 2.0-second tumbling windows.

---

## 2. Architecture & Pure CSV Storage (100% Offline)

* **No Remote Backend:** Completely offline. Eliminates cellular handover disconnects and latency spikes during bus transit.
* **No SQLite Database:** Direct streaming to three clean CSV files in device storage:
  1. `sensor_raw.csv`: High-frequency timestamped sensor tuples ($t_{\text{ns}}, x, y, z, \text{lux}, \text{rate}_{\text{req}}$).
  2. `window_results.csv`: 2.0-second window features ($\mu_{\text{mag}}, \sigma^2_{\text{mag}}, \bar{L}$), ground truth, prediction, and correctness boolean.
  3. `trials_summary.csv`: Summary metadata per completed trial (accuracy, actual frequency, repetitions).
* **One-Click Export:** Tap **"Export CSV Files"** to send data directly to PC, Google Drive, or Email via Android ShareSheet.

---

## 3. Experimental Protocol (480 Labelled Windows)

* **Total Trials:** 24 trials ($4\text{ contexts} \times 2\text{ sampling rates [5 Hz & 50 Hz]} \times 3\text{ repetitions}$).
* **Per-Trial Duration:** 40 seconds of usable data ($20\text{ windows} \times 2.0\text{ seconds}$).
* **Transition Rejection:** A 5-second countdown precedes every trial to allow placing the device into the target context; countdown sensor data is explicitly discarded.
* **Total Usable Windows:** $24 \times 20 = \mathbf{480\text{ windows}}$.

---

## 4. How to Build & Install

### Option A: Using Command Line (Gradle)
```bash
# Connect your phone via USB with USB Debugging enabled
adb devices

# Build and install debug APK onto the device
./gradlew installDebug
```

### Option B: Using Android Studio / VS Code
1. Open the `Context_Sense` folder in Android Studio or VS Code.
2. Select your connected device (Samsung Galaxy A25).
3. Click **Run** (`Shift + F10`).

---

## 5. Offline Data Analysis & Confusion Matrices

Once trials are recorded and CSV files exported to your computer:

```bash
# Install analysis dependencies (one-time)
pip install pandas matplotlib seaborn scikit-learn

# Run analysis script
python analyze_data.py --results window_results.csv --raw sensor_raw.csv --summary trials_summary.csv
```

Outputs produced:
* Two $4 \times 4$ confusion matrix heatmaps (`cm_5Hz.png` and `cm_50Hz.png`).
* Overall accuracy and per-context precision/recall/F1 tables.
* Hardware sensor sampling rate analysis (actual delivered Hz vs requested 5 Hz and 50 Hz).

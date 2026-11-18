# CS4473 Mobile Computing - AI Usage & Source Attribution Log
**Project Title:** Recognising Everyday Phone Contexts Using Raw Android Sensors  
**App Name:** ContextSense  
**Group:** Group 21  
**Members:**  
- Sukithan T. – 220625R  
- Nivedshanker K. – 220436M  

---

## 1. AI Tool Usage Log

| Tool | Purpose | How the Output Was Used & Verified |
| :--- | :--- | :--- |
| **Antigravity AI (Google DeepMind)** | Architecture planning & scaffolding | Generated initial Jetpack Compose project scaffolding, UI screen structure, and build configuration files. All code was reviewed, adapted for Android 14/15/16, and checked for deprecated APIs. |
| **Antigravity AI (Google DeepMind)** | Offline data analysis script | Assisted in structuring `analyze_data.py` with Pandas, Scikit-learn confusion matrix generator, and Seaborn heatmaps. Verified against assignment requirements. |

> **Academic Integrity Statement:**  
> All physical sensor measurements, ground-truth labels, and experimental evaluations were collected firsthand using a physical Samsung Galaxy A25 smartphone. No sensor data or experimental measurements were synthetically generated or fabricated.

---

## 2. Code Attribution & Source Documentation

| File / Component | Function / Block | Source / Reference | Modifications Made by Group |
| :--- | :--- | :--- | :--- |
| `SensorCollector.kt` | `onSensorChanged` | Android Official Documentation (`SensorEventListener` API) | Added custom microsecond rate registration (5 Hz vs 50 Hz), moving-average hardware event rate calculation ($\Delta t$), and combined accelerometer/light tuple tracking. |
| `WindowAggregator.kt` | `emitWindow` | Standard Signal Processing Formulations | Implemented orientation-invariant Euclidean acceleration magnitude calculation ($||a|| = \sqrt{x^2+y^2+z^2}$) and sample variance calculation ($\frac{1}{N-1}\sum (x-\mu)^2$) over 2.0s tumbling windows. |
| `RuleClassifier.kt` | `classify` | Group 21 Original Algorithm | Authored pure Kotlin decision-tree thresholds based on separate pilot calibration data (Desk, Hand Walking, Pocket Walking, Moving Bus, Unknown). |
| `CsvStorageManager.kt` | File streaming & ShareIntent | Android Developers Guide (`FileProvider`) | Configured continuous streaming writes to app-specific external storage (`sensor_raw.csv`, `window_results.csv`, `trials_summary.csv`) and Android ShareSheet export. |

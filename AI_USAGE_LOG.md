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
| **Antigravity AI (Google DeepMind)** | Architecture planning & Compose UI scaffolding | Assisted with Jetpack Compose UI screens (`DashboardScreen`, `SetupScreen`, `LiveTrialScreen`, `ResultsScreen`, `HistoryScreen`), 24-slot matrix tracker, and Gradle configuration. Reviewed and tested on Samsung Galaxy A25 (Android 16). |
| **Antigravity AI (Google DeepMind)** | Pilot data diagnosis & rule refinement (`pilot-v5`) | Assisted in diagnosing hardware timestamp intervals (`6.25 Hz` / `160 ms` minimum clock divider on Galaxy A25, `50 Hz` OS sensor multiplexing, and 30s screen-timeout sensor freeze) from our real 28-trial pilot CSVs, and refining `WindowAggregator.kt`, `RuleClassifier.kt`, `rule_classifier.py`, and `analyze_data.py`. Verified via automated JUnit & parity tests. |

> **Academic Integrity Statement:**  
> All physical sensor measurements, ground-truth labels, pilot recordings, and final experimental evaluations were collected firsthand by Group 21 using a physical Samsung Galaxy A25 smartphone. No sensor data or experimental measurements were synthetically generated or fabricated.

---

## 2. Code Attribution & Source Documentation

| File / Component | Function / Block | Source / Reference | Modifications Made by Group |
| :--- | :--- | :--- | :--- |
| `SensorCollector.kt` & `RateGuard.kt` | `onSensorChanged`, `accept` | Android Official Documentation (`SensorManager` / `SensorEventListener` API) | Implemented native `6.25 Hz` (`160,000 µs`) and `50 Hz` (`20,000 µs`) listener registration, independent anchored schedule guard (`RateGuard`) to filter `50 Hz` OS bursts without dropping native `6.25 Hz` events, and raw `accepted` vs `raw_dropped` logging. |
| `WindowAggregator.kt` | `emitWindow` | Standard Signal Processing Formulations | Implemented 2.0s non-overlapping tumbling windows, Euclidean magnitude variance, unit direction-cosine `orientationStability`, verticality ratio ($|\bar{a}_y|/\|\bar{a}\|$), and per-lag Nyquist-checked Pearson autocorrelation cadence estimation. |
| `RuleClassifier.kt` & `rule_classifier.py` | `classify` (`pilot-v5`) | Group 21 Rule-Based Algorithm | Calibrated hierarchical thresholds (`Desk`, `Pocket Walking`, `Hand Walking`, `Moving Bus`, `Unknown`) from separate Samsung Galaxy A25 pilot trials, using `meanAz` for flat desk check, `orientationStability` to separate limb swing from seated bus vibration, and `meanLux` as a pocket consistency check. |
| `ContextSenseViewModel.kt` & `LiveTrialScreen.kt` | `startTrial`, `finishTrial` | Android `PowerManager` & `WindowManager` APIs | Added 5s transition countdown rejection, `FLAG_KEEP_SCREEN_ON` + 60s-bounded `PARTIAL_WAKE_LOCK` to prevent mid-trial sleep, atomic 20-window CSV persistence, and 24-slot repetition auto-advance. |
| `CsvStorageManager.kt` | CSV persistence & `createShareIntent` | Android Developers Guide (`FileProvider`) | Implemented atomic batch writes to `sensor_raw.csv`, `window_results.csv`, and `trials_summary.csv` plus Android ShareSheet export. |

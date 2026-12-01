# CS4473 Mobile Computing - AI Usage & Source Attribution Log

**Project Title:** Recognising Everyday Phone Contexts Using Raw Android Sensors  
**App Name:** ContextSense  
**Group:** Group 21  
**Members:**
- Sukithan T. – `220625R`
- Nivedshanker K. – `220436M`

---

## 1. AI Tool Usage Log

Group 21 planned the system architecture, application workflow, experimental methodology and underlying context-recognition logic. Antigravity AI generated the application code and supporting analysis scripts based on the group's requirements. The group reviewed and tested the generated code and made manual changes where necessary.

| Tool | Purpose | How the Output Was Used & Verified |
| :--- | :--- | :--- |
| **Antigravity AI (Google)** | Application code generation | Generated the Kotlin application, Jetpack Compose screens (`DashboardScreen`, `SetupScreen`, `LiveTrialScreen`, `ResultsScreen`, `HistoryScreen`), MVVM state management and Gradle configuration based on the architecture planned by Group 21. The group reviewed, tested and modified the code where necessary on a Samsung Galaxy A25 (Android 16). |
| **Antigravity AI (Google)** | Sensor processing and `pilot-v7` classifier | Implemented the group's underlying context-recognition logic and assisted with threshold refinement, hardware timestamp diagnosis, unexpected sensor delivery, screen-timeout interruptions and walking/bus motion differences using physical pilot CSVs. Generated and updated `WindowAggregator.kt`, `RuleClassifier.kt`, `rule_classifier.py` and `analyze_data.py`. Reported parity tests produced zero mismatches across 6,000 synthetic test vectors and 560 real windows. |
| **Antigravity AI (Google)** | Documentation and statistical analysis | Generated supporting analysis scripts and assisted in structuring `PROJECT_REPORT_MASTER_GUIDE.md`. Statistical summaries and confusion matrices were calculated using physical sensor recordings collected by Group 21. |
| **Generative AI** | Mathematical formulations | Assisted in obtaining and expressing selected equations used in the research report, including sensor-feature and sampling-rate formulations. |
| **ChatGPT Plus (OpenAI)** | Report drafting and LaTeX template | Generated the initial report draft and complete two-column LaTeX template using the group's project information and experimental findings. Assisted with equation formatting, tables, diagrams and condensing the report to 3–4 pages. The group subsequently reviewed and modified the report content and LaTeX code. |

> **Academic Integrity Statement:** Group 21 planned the architecture and underlying context-recognition logic, conducted the physical experiments and collected the sensor measurements and ground-truth labels. Antigravity AI generated the source code and analysis scripts, with manual changes made by the group where necessary. The collected dataset contained 41,060 raw sensor records, including exploratory recordings; the final evaluation used 34,460 raw records across 23 valid trials and 460 labelled windows. Synthetic test vectors were used only for software verification and were excluded from the reported experimental accuracy. No experimental sensor measurements were fabricated or AI-generated.

---

## 2. Code Attribution & Source Documentation

| File / Component | Function / Block | Source / Reference | Group Contribution & AI-Generated Implementation |
| :--- | :--- | :--- | :--- |
| `SensorCollector.kt` & `RateGuard.kt` | `onSensorChanged`, `accept` | Android Official Documentation (`SensorManager` / `SensorEventListener` APIs) | Group 21 specified sensor acquisition and sampling requirements. Antigravity generated 6.25 Hz (160,000 µs) and 50 Hz (20,000 µs) listener registration, `Float.NaN` light caching, anchored sampling control and accepted/dropped event logging. |
| `WindowAggregator.kt` | `emitWindow` | Standard signal-processing formulations and AI-assisted guidance | Antigravity implemented the group's window-based processing approach, including 2.0s non-overlapping windows, acceleration magnitude variance, `orientationStability`, verticality ratio and Nyquist-checked autocorrelation cadence estimation. |
| `RuleClassifier.kt` & `rule_classifier.py` | `classify` (`pilot-v7`) | Group 21 context-recognition logic and AI-assisted refinement | Group 21 planned the hierarchical recognition logic for Desk, Pocket Walking, dual-mode Hand Walking, Moving Bus and Unknown. Antigravity generated the Kotlin and Python implementations and assisted with numerical threshold refinement using separate physical pilot trials. |
| `ContextSenseViewModel.kt` & `LiveTrialScreen.kt` | `startTrial`, `finishTrial` | Android `PowerManager` & `WindowManager` APIs | Antigravity implemented the group's recording workflow, including 5s countdown rejection, 250 ms listener teardown pause, `FLAG_KEEP_SCREEN_ON`, 60s-bounded `PARTIAL_WAKE_LOCK` and 20-window CSV persistence. |
| `CsvStorageManager.kt` | CSV persistence & `createShareIntent` | Android Developers Guide (`FileProvider`) | Antigravity generated CSV persistence and sharing for `sensor_raw.csv`, `window_results.csv` and `trials_summary.csv` based on the group's export requirements. |
| `analyze_data.py` | `main`, `report_rate`, `parity_check` | Python (`pandas`, `numpy`, `seaborn`, `matplotlib`) | Antigravity generated scripts for hardware timestamp rates, 4 × 5 confusion matrices (`cm_6_25Hz.png`, `cm_50Hz.png`), repetition mean/SD and Kotlin-to-Python parity checks. Physical input data was collected by Group 21. |
| `main.tex` | Report content, equations and formatting | ChatGPT Plus-generated LaTeX template and group-provided project information | ChatGPT generated the initial report and LaTeX code. Group 21 reviewed and modified the content and template before submission. Selected mathematical formulations were obtained with AI assistance. |

The group reviewed and physically tested the AI-generated application and made manual modifications where required. Both members accept responsibility for the submitted implementation, experimental methodology and reported findings.
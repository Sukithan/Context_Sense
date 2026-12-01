# CS4473 Mobile Computing - AI Usage & Source Attribution Log

**Project Title:** Recognising Everyday Phone Contexts Using Raw Android Sensors  
**App Name:** ContextSense  
**Group:** Group 21 — Sukithan T. (`220625R`) & Nivedshanker K. (`220436M`)

---

## 1. AI Tool Usage Summary

Group 21 designed the experimental plan, application workflow, and context-recognition rules. AI tools were used to assist with code implementation, pilot data debugging, and LaTeX formatting, after which the group reviewed, modified, and verified everything on a physical Samsung Galaxy A25 (Android 16).

| Tool | Purpose | How the Output Was Used & Verified |
| :--- | :--- | :--- |
| **Antigravity AI (Google)** | Android app & Python analysis implementation | Generated the Kotlin/Compose UI, MVVM state flow, sensor pacing, feature extraction, rule classifier, and offline Python evaluation scripts from Group 21's specifications; tested and refined on physical pilot recordings. |
| **ChatGPT Plus (OpenAI)** | Report organisation, equations & LaTeX layout | Assisted with formatting mathematical expressions and structuring the two-column LaTeX template using Group 21's verified experimental findings; reviewed and edited manually before submission. |

---

## 2. Source & Component Attribution

| System Component | Source / Reference | Group Contribution & Modifications |
| :--- | :--- | :--- |
| **Sensor Acquisition & Sampling Control** | Android `SensorManager` / `SensorEventListener` Docs + Antigravity AI | Configured `6.25 Hz` and `50 Hz` raw accelerometer/light collection, on-change light caching, and timestamp-based rate pacing (`RateGuard`). |
| **Windowing & Feature Extraction** | Standard signal-processing formulas + Antigravity AI | Implemented 2-second non-overlapping windows, magnitude variance, verticality ratio, 3D orientation stability, and Nyquist-checked autocorrelation. |
| **Rule-Based Context Classifier** | Group 21 rule design + Antigravity AI | Designed hierarchical rules for `Desk`, `Pocket Walking`, dual-mode `Hand Walking`, `Moving Bus`, and `Unknown`; calibrated thresholds using separate Galaxy A25 pilot runs. |
| **Trial Lifecycle & CSV Export** | Android `PowerManager` & `FileProvider` Docs + Antigravity AI | Added 5-second transition countdown, screen-on / wake-lock protection against timeout freezes, and CSV export. |
| **Offline Analysis & Report** | Python (`pandas`, `numpy`, `matplotlib`, `seaborn`) + Antigravity AI / ChatGPT Plus | Computed measured sampling rates, confusion matrices, and repetition statistics from Group 21's physical recordings and formatted the final report. |

---

> **Academic Integrity Statement:** All experimental sensor data and ground-truth labels (`41,060` raw records; `23` valid target-context trials / `460` windows evaluated) were collected firsthand by Group 21 on a physical smartphone. Synthetic test vectors were used solely for unit testing and excluded from reported results. Both members take full responsibility for the submitted code, data, and report.

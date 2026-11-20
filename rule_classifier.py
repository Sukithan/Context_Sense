"""Python mirror of RuleClassifier.kt (rules_version pilot-v4).

CALIBRATION STATUS: every threshold is PILOT-CALIBRATED, NOT INDEPENDENTLY VALIDATED.
Moving Bus thresholds are uncalibrated placeholders (no bus pilot data exists).
Do not tune on the final evaluation dataset. Keep identical to RuleClassifier.kt;
parity is checked by app/src/test (ClassifierParityTest) against parity_fixture.csv.

float32 is used for inputs and thresholds so comparisons match Kotlin's Float exactly.
"""
import numpy as np

F = np.float32
RULES_VERSION = "pilot-v4"

PARAMS = dict(
    stationary_variance=F(0.045), stationary_stability=F(0.020),
    walk_variance_min=F(0.60), gait_periodicity_min=F(0.10), gait_min_peaks=1,
    cadence_min=F(0.8), cadence_max_50hz=F(2.6), cadence_max_5hz=F(2.4),
    pocket_vert_min=F(0.80), hand_vert_max=F(0.65), pocket_lux_contradiction=F(30.0),
    bus_variance_min=F(0.045), bus_variance_max=F(2.00),   # bus: UNCALIBRATED placeholder
)

DESK, HAND, POCKET, BUS, UNKNOWN = "Desk", "Hand Walking", "Pocket Walking", "Moving Bus", "Unknown"
ENUM_NAME = {DESK: "DESK", HAND: "HAND_WALKING", POCKET: "POCKET_WALKING", BUS: "MOVING_BUS", UNKNOWN: "UNKNOWN"}


def classify(variance, stability, freq, periodicity, peaks, vert, lux, effective_fs, sample_count, p=PARAMS):
    """lux may be None/NaN (no light reading). Returns a display-name label."""
    v, stab, freq, per, vert = F(variance), F(stability), F(freq), F(periodicity), F(vert)
    fs = F(effective_fs)
    lux = None if lux is None or (isinstance(lux, float) and np.isnan(lux)) else F(lux)
    low_rate = (F(0.01) <= fs <= F(15.0)) or int(sample_count) < 20

    if v < p["stationary_variance"] and stab < p["stationary_stability"]:
        return DESK

    cmax = p["cadence_max_5hz"] if low_rate else p["cadence_max_50hz"]
    has_gait = (v >= p["walk_variance_min"] and p["cadence_min"] <= freq <= cmax
                and int(peaks) >= p["gait_min_peaks"] and per >= p["gait_periodicity_min"])
    if has_gait:
        if vert >= p["pocket_vert_min"]:
            return UNKNOWN if (lux is not None and lux > p["pocket_lux_contradiction"]) else POCKET
        if vert <= p["hand_vert_max"]:
            return HAND
        return UNKNOWN

    if p["bus_variance_min"] <= v <= p["bus_variance_max"]:
        return BUS
    return UNKNOWN

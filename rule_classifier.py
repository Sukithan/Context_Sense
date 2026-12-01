"""Python mirror of RuleClassifier.kt (rules_version pilot-v7).

CALIBRATION STATUS: Pilot-calibrated on Samsung Galaxy A25 pilot recordings
(Desk, Pocket Walking, Moving Bus, and both screen-watching & side-carry Hand Walking at 6.25 Hz and 50 Hz).
Do not tune on the separate 24-trial final evaluation dataset.
Keep identical to RuleClassifier.kt; parity is checked by ClassifierParityTest against parity_fixture.csv.

float32 is used for inputs and thresholds so comparisons match Kotlin's Float exactly.
"""
import numpy as np

F = np.float32
RULES_VERSION = "pilot-v7"

PARAMS = dict(
    stationary_variance=F(0.050),
    stationary_stability=F(0.005),
    desk_min_az=F(8.80),
    desk_max_vert=F(0.25),

    # Mode A: Carrying/swinging phone in hand (up to 84% tilt for side-carry)
    hand_walk_variance_min=F(1.10),
    hand_stability_min=F(0.015),
    hand_vert_max=F(0.84),

    # Mode B: Watching-screen hand walking (<= 55% viewing tilt)
    screen_walk_variance_min=F(0.75),
    screen_walk_stability_min=F(0.0085),
    screen_walk_periodicity_min=F(0.28),
    screen_walk_min_peaks=2,
    screen_walk_vert_max=F(0.55),

    # Pocket walking (>= 88% upright in pocket)
    pocket_walk_variance_min=F(1.45),
    pocket_stability_min=F(0.030),
    pocket_vert_min=F(0.88),
    pocket_lux_contradiction=F(30.0),

    # Shared cadence bounds
    gait_periodicity_min=F(0.10),
    gait_min_peaks=1,
    cadence_min=F(0.72),
    cadence_max_high_rate=F(2.60),
    cadence_max_low_rate=F(2.55),

    # Seated Moving Bus
    bus_variance_min=F(0.010),
    bus_variance_max=F(6.00),
    bus_stability_max=F(0.035),
)

DESK, HAND, POCKET, BUS, UNKNOWN = "Desk", "Hand Walking", "Pocket Walking", "Moving Bus", "Unknown"
ENUM_NAME = {DESK: "DESK", HAND: "HAND_WALKING", POCKET: "POCKET_WALKING", BUS: "MOVING_BUS", UNKNOWN: "UNKNOWN"}


def classify(variance, stability, freq, periodicity, peaks, vert, mean_az, lux, effective_fs, sample_count, p=PARAMS):
    """lux may be None/NaN (no light reading). Returns a display-name label."""
    v, stab, freq, per, vert, az = F(variance), F(stability), F(freq), F(periodicity), F(vert), F(mean_az)
    fs = F(effective_fs)
    pks = int(peaks)
    lux = None if lux is None or (isinstance(lux, float) and np.isnan(lux)) else F(lux)
    low_rate = (F(0.01) <= fs <= F(15.0)) or int(sample_count) < 20

    # Step 1: Flat & stationary on a table -> Desk
    if (v < p["stationary_variance"] and stab < p["stationary_stability"]
            and az >= p["desk_min_az"] and vert <= p["desk_max_vert"]):
        return DESK

    # Step 2: Active walking (Pocket, or Mode A / Mode B Hand Walking)
    cmax = p["cadence_max_low_rate"] if low_rate else p["cadence_max_high_rate"]
    in_cadence = p["cadence_min"] <= freq <= cmax
    has_basic_cadence = (in_cadence and pks >= p["gait_min_peaks"] and per >= p["gait_periodicity_min"])

    if has_basic_cadence:
        if vert >= p["pocket_vert_min"] and v >= p["pocket_walk_variance_min"] and stab >= p["pocket_stability_min"]:
            return UNKNOWN if (lux is not None and lux > p["pocket_lux_contradiction"]) else POCKET

        is_swinging_hand = (vert <= p["hand_vert_max"]
                            and v >= p["hand_walk_variance_min"]
                            and stab >= p["hand_stability_min"])
        is_screen_walk = (vert <= p["screen_walk_vert_max"]
                          and v >= p["screen_walk_variance_min"]
                          and stab >= p["screen_walk_stability_min"]
                          and per >= p["screen_walk_periodicity_min"]
                          and pks >= p["screen_walk_min_peaks"])
        if is_swinging_hand or is_screen_walk:
            return HAND

        if (p["hand_vert_max"] < vert < p["pocket_vert_min"]
                and v >= p["hand_walk_variance_min"] and stab >= p["bus_stability_max"]):
            return UNKNOWN

    # Step 3: Seated bus transit vibration
    if p["bus_variance_min"] <= v <= p["bus_variance_max"] and stab < p["bus_stability_max"]:
        return BUS

    # Step 4: Ambiguous / extreme jolt / transition
    return UNKNOWN

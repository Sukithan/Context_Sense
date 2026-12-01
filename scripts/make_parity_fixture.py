"""Generate app/src/test/resources/parity_fixture.csv for rules_version pilot-v7.

Rows are SYNTHETIC feature vectors (boundary values, seeded random combos) - NOT sensor measurements.
Expected labels come from rule_classifier.py; ClassifierParityTest asserts Kotlin gives the same label.
"""
import csv
import os
import random
import sys

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
from rule_classifier import classify, ENUM_NAME

var = [0, 0.0099, 0.01, 0.0499, 0.050, 0.5, 0.749, 0.75, 1.099, 1.10, 1.449, 1.45, 3.0, 6.0, 6.01, 15.0]
stab = [0, 0.0049, 0.005, 0.0084, 0.0085, 0.0149, 0.015, 0.0299, 0.030, 0.0349, 0.035, 0.25]
freq = [0, 0.71, 0.72, 1.5, 2.55, 2.56, 2.60, 2.61, 3.2]
per = [0, 0.099, 0.10, 0.279, 0.28, 0.6]
peaks = [0, 1, 2, 4]
vert = [0.1, 0.25, 0.26, 0.55, 0.56, 0.74, 0.84, 0.86, 0.879, 0.88, 0.98]
az = [0.5, 8.79, 8.80, 9.8]
lux = [None, 0, 30, 30.01, 200]
fs = [(6.25, 12), (50.0, 100), (15.0, 30), (15.01, 30), (50.0, 19)]

rng = random.Random(1234)
rows = []
for _ in range(6000):
    rows.append((
        rng.choice(var), rng.choice(stab), rng.choice(freq), rng.choice(per),
        rng.choice(peaks), rng.choice(vert), rng.choice(az), rng.choice(lux),
        *rng.choice(fs)
    ))

path = os.path.join("app", "src", "test", "resources", "parity_fixture.csv")
os.makedirs(os.path.dirname(path), exist_ok=True)
counts = {}
with open(path, "w", newline="") as f:
    w = csv.writer(f)
    w.writerow([
        "motion_variance", "orientation_stability", "dominant_frequency", "periodicity",
        "peak_count", "vertical_ratio", "mean_az", "mean_lux",
        "effective_fs", "sample_count", "expected_enum"
    ])
    for v, s, fr, p, pk, vr, z, lx, e, n in rows:
        label = classify(v, s, fr, p, pk, vr, z, lx, e, n)
        counts[label] = counts.get(label, 0) + 1
        w.writerow([v, s, fr, p, pk, vr, z, "" if lx is None else lx, e, n, ENUM_NAME[label]])
print(len(rows), "rows;", counts)

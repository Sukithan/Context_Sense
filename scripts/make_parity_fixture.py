"""Generate app/src/test/resources/parity_fixture.csv.

Rows are SYNTHETIC feature vectors (boundary values, seeded random combos) - NOT sensor measurements.
Expected labels come from rule_classifier.py; ClassifierParityTest asserts Kotlin gives the same label.
"""
import csv, itertools, os, random
from rule_classifier import classify, ENUM_NAME

var = [0, 0.044999, 0.045, 0.3, 0.5999, 0.6, 1.0, 1.999, 2.0, 2.001, 5, 20]
stab = [0.005, 0.0199, 0.02, 0.5]
freq = [0, 0.79, 0.8, 1.5, 2.39, 2.4, 2.41, 2.5, 2.6, 2.61, 3.2]
per = [0, 0.0999, 0.1, 0.5]
peaks = [0, 1, 3]
vert = [0.1, 0.65, 0.6501, 0.7, 0.7999, 0.8, 0.95]
lux = [None, 0, 30, 30.01, 200]
fs = [(6.25, 12), (50.0, 100), (20.0, 40), (15.0, 30), (15.01, 30), (50.0, 19)]

combos = list(itertools.product(var, stab, freq, per, peaks, vert, lux, fs))
random.Random(1234).shuffle(combos)
combos = combos[:6000]

path = os.path.join("app", "src", "test", "resources", "parity_fixture.csv")
os.makedirs(os.path.dirname(path), exist_ok=True)
counts = {}
with open(path, "w", newline="") as f:
    w = csv.writer(f)
    w.writerow(["motion_variance", "orientation_stability", "dominant_frequency", "periodicity", "peak_count",
                "vertical_ratio", "mean_lux", "effective_fs", "sample_count", "expected_enum"])
    for v, s, fr, p, pk, vr, lx, (e, n) in combos:
        label = classify(v, s, fr, p, pk, vr, lx, e, n)
        counts[label] = counts.get(label, 0) + 1
        w.writerow([v, s, fr, p, pk, vr, "" if lx is None else lx, e, n, ENUM_NAME[label]])
print(len(combos), "rows;", counts)

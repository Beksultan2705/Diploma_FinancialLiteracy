"""Exploratory: is the S5-S1 result stable when the bootstrap is longer and the seed changes?"""
import json
import numpy as np
from joblib import Parallel, delayed
import appcode, corpus, nlp


def resample(diff_data, seed, b=20000):
    (a, base), rng = diff_data, np.random.default_rng(seed)
    f1 = lambda c: 100 * np.mean([2 * c[:, k, k] / (c[:, k].sum(1) + c[:, :, k].sum(1)) for k in range(4)])
    d = np.empty(b)
    for j in range(b):
        i = np.concatenate([16 * k + rng.integers(0, 16, 16) for k in range(4)])
        d[j] = f1(a[:, i].sum(1)) - f1(base[:, i].sum(1))
    n = int(min((d <= 0).sum(), (d >= 0).sum()))
    return dict(seed=seed, b=b, lo=np.percentile(d, 2.5), hi=np.percentile(d, 97.5), crossing=n, p=2 * (1 + n) / (b + 1))


if __name__ == "__main__":
    d = nlp.Data(42, "corpus")
    names = [m for c in corpus.CLASSES for m in corpus.MERCHANTS[c]]
    ci = {c: i for i, c in enumerate(corpus.CLASSES)}
    mi, yi = np.array([names.index(m) for m in d.merchant]), np.array([ci[v] for v in d.y])
    runs = Parallel(n_jobs=5)(delayed(nlp.run)(d, s, "group", r) for s in ("S5", "S1") for r in range(nlp.REPEATS))
    conf = {s: np.zeros((nlp.REPEATS, 64, 4, 4)) for s in ("S5", "S1")}
    for s, _, r, _, p in runs:
        np.add.at(conf[s][r], (mi, yi, np.array([ci[v] for v in p])), 1)
    out = Parallel(n_jobs=5)(delayed(resample)((conf["S5"], conf["S1"]), s) for s in range(1, 6))
    (appcode.OUT / "bootstrap_check.json").write_text(json.dumps(out, indent=1, default=float), encoding="utf-8")
    for o in out:
        print(o)

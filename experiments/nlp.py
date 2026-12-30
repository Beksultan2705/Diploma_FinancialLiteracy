"""Experiment A: classification with seen and unseen merchants."""
import csv, json, time
import numpy as np
from joblib import Parallel, delayed
from sklearn.feature_extraction.text import CountVectorizer, TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import f1_score
from sklearn.model_selection import GroupKFold, StratifiedGroupKFold, StratifiedKFold
from sklearn.naive_bayes import MultinomialNB
from sklearn.pipeline import make_pipeline, make_union
import appcode, corpus

REPEATS, B = 10, 2000
STAGES = ["S1", "S2", "S3", "S4", "S5"]


def model(stage):
    word = TfidfVectorizer(ngram_range=(1, 2), sublinear_tf=True)
    if stage == "S2":
        return make_pipeline(CountVectorizer(ngram_range=(1, 2)), MultinomialNB())
    if stage == "S5":
        word = make_union(word, TfidfVectorizer(analyzer="char_wb", ngram_range=(3, 5), sublinear_tf=True))
    return make_pipeline(word, LogisticRegression(C=2.0, max_iter=2000))


class Data:
    def __init__(self, seed, name):
        rows = corpus.build(seed)
        self.merchant, self.y, self.template, self.raw = map(np.array, zip(*rows))
        notes = appcode.annotate(list(self.raw), name)
        self.accepted = np.array([n[0] for n in notes])
        self.clean = np.array([n[1] for n in notes])
        self.s1 = np.array([n[2] for n in notes])
        self.amount = np.array([n[3] for n in notes])

    def predict(self, stage, train, test):
        if stage == "S1":
            return self.s1[test]
        x = self.raw if stage in ("S2", "S3") else self.clean
        return model(stage).fit(x[train], self.y[train]).predict(x[test])

    def folds(self, scheme, seed):
        kinds = dict(stratified=StratifiedKFold, group=GroupKFold, balanced_group=StratifiedGroupKFold)
        k = kinds[scheme](5, shuffle=True, random_state=seed)
        return list(k.split(self.raw, self.y, self.merchant))


def macro(y, p):
    return 100 * f1_score(y, p, average="macro", labels=corpus.CLASSES, zero_division=0)


def run(d, stage, scheme, seed):
    pred, scores = np.empty(len(d.y), dtype=object), []
    for tr, te in d.folds(scheme, seed):
        pred[te] = d.predict(stage, tr, te)
        scores.append(macro(d.y[te], pred[te].astype(str)))
    return stage, scheme, seed, scores, pred.astype(str)


def run_double(d, seed):
    """Neither the merchant nor the template of a test alert occurs in training."""
    parts = np.random.default_rng(seed).permutation(len(corpus.TEMPLATES)) % 3
    pred = np.empty(len(d.y), dtype=object)
    for tr, te in d.folds("group", seed):
        for k in range(3):
            a, b = tr[parts[d.template[tr]] != k], te[parts[d.template[te]] == k]
            pred[b] = d.predict("S5", a, b)
    return macro(d.y, pred.astype(str))


def bootstrap(d, preds):
    """preds[stage]: one out-of-fold prediction vector per repeat."""
    names = np.array([m for c in corpus.CLASSES for m in corpus.MERCHANTS[c]])
    mi = np.searchsorted(np.sort(names), d.merchant)
    order = np.argsort(np.argsort(names))
    ci = {c: i for i, c in enumerate(corpus.CLASSES)}
    yi = np.array([ci[v] for v in d.y])
    conf = {}
    for s, ps in preds.items():
        conf[s] = np.zeros((len(ps), 64, 4, 4))
        for r, p in enumerate(ps):
            np.add.at(conf[s][r], (mi, yi, np.array([ci[v] for v in p])), 1)

    def f1(c):
        tp = np.einsum("rkk->rk", c)
        return 100 * (2 * tp / (c.sum(1) + c.sum(2))).mean()

    rng = np.random.default_rng(42)
    draws = [np.concatenate([order[16 * k + rng.integers(0, 16, 16)] for k in range(4)]) for _ in range(B)]
    out = {}
    for other in ("S1", "S3", "S4"):
        diff = np.array([f1(conf["S5"][:, i].sum(1)) - f1(conf[other][:, i].sum(1)) for i in draws])
        p = min(1.0, 2 * (1 + min((diff <= 0).sum(), (diff >= 0).sum())) / (B + 1))
        out[f"S5-{other}"] = dict(diff=f1(conf["S5"].sum(1)) - f1(conf[other].sum(1)),
                                  lo=np.percentile(diff, 2.5), hi=np.percentile(diff, 97.5), p=p)
    running = 0
    for rank, k in enumerate(sorted(out, key=lambda k: out[k]["p"])):
        running = max(running, min(1.0, out[k]["p"] * (3 - rank)))
        out[k]["p_holm"] = running
    return out


def latency(d):
    out = {}
    for s in STAGES[1:]:
        x = d.raw if s in ("S2", "S3") else d.clean
        m = model(s).fit(x, d.y)
        t = []
        for _ in range(20):
            a = time.perf_counter(); m.predict(x); t.append(time.perf_counter() - a)
        one = []
        for v in x[:200]:
            a = time.perf_counter(); m.predict([v]); one.append(time.perf_counter() - a)
        out[s] = dict(batch_ms=1e3 * np.median(t) / len(x), single_ms=1e3 * np.median(one))
    return out


def main():
    appcode.OUT.mkdir(parents=True, exist_ok=True)
    d = Data(42, "corpus")
    with open(appcode.OUT / "corpus.csv", "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f)
        w.writerow(["merchant", "class", "template", "raw", "sanitized", "accepted_by_filter", "s1_label"])
        w.writerows(zip(d.merchant, d.y, d.template, d.raw, d.clean, d.accepted, d.s1))
    par = Parallel(n_jobs=6)
    runs = par(delayed(run)(d, s, k, r) for s in STAGES for k in ("stratified", "group") for r in range(REPEATS))
    table, preds = {s: {} for s in STAGES}, {s: [] for s in STAGES}
    for s in STAGES:
        for k in ("stratified", "group"):
            v = np.concatenate([x[3] for x in runs if x[0] == s and x[1] == k])
            table[s][k] = dict(mean=v.mean(), sd=v.std(ddof=1))
        table[s]["group_pooled"] = float(np.mean([macro(d.y, x[4]) for x in runs if x[0] == s and x[1] == "group"]))
        preds[s] = [x[4] for x in runs if x[0] == s and x[1] == "group"]
        table[s]["gap"] = table[s]["stratified"]["mean"] - table[s]["group"]["mean"]
    balanced = par(delayed(run)(d, s, "balanced_group", r) for s in ("S1", "S5") for r in range(REPEATS))
    double = np.array(par(delayed(run_double)(d, r) for r in range(REPEATS)))
    pooled = np.array([macro(d.y, p) for p in preds["S5"]])
    others = [Data(s, f"seed{s}") for s in range(1, 6)]
    sens = par(delayed(run)(o, "S5", k, 0) for o in others for k in ("stratified", "group"))
    covered = {c: sum(len(set(d.s1[d.merchant == m]) - {"Other"}) > 0 for m in corpus.MERCHANTS[c]) for c in corpus.CLASSES}
    res = dict(n=len(d.y), accepted=int(d.accepted.sum()), amount_lost=int((d.amount == 0).sum()),
               balanced_group_pooled={s: float(np.mean([macro(d.y, x[4]) for x in balanced if x[0] == s])) for s in ("S1", "S5")}, table=table, bootstrap=bootstrap(d, preds),
               s1_covered_merchants=covered,
               per_class_f1={s: dict(zip(corpus.CLASSES, np.mean([100 * f1_score(d.y, p, average=None, labels=corpus.CLASSES) for p in preds[s]], 0))) for s in ("S1", "S5")},
               unseen_merchant_pooled=dict(mean=pooled.mean(), sd=pooled.std(ddof=1)),
               unseen_merchant_and_template=dict(mean=double.mean(), sd=double.std(ddof=1)),
               corpus_seeds={k: [float(np.mean(x[3])) for x in sens if x[1] == k] for k in ("stratified", "group")})
    (appcode.OUT / "nlp.json").write_text(json.dumps(res, indent=1, default=float), encoding="utf-8")
    (appcode.OUT / "latency.json").write_text(json.dumps(latency(d), indent=1), encoding="utf-8")


if __name__ == "__main__":
    appcode.compile_app()
    main()

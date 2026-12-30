"""Experiment B: the app's rule memory over 180 days."""
import json, random
from concurrent.futures import ThreadPoolExecutor
import numpy as np
import appcode, corpus

RUNS, DAYS, PER_DAY, MOVE = 50, 180, 5, 61
COND = {"A": ["none", "full", "noreset", "always", "noisy"], "B": ["none", "full"]}
WINDOWS = {"1-5": (1, 5), "14-30": (14, 30), "31-60": (31, 60), "61-65": (61, 65), "66-90": (66, 90), "91-180": (91, 180)}


def events(scenario, noisy):
    home = [(m, c) for c in corpus.CLASSES for m in corpus.MERCHANTS[c]]
    away = [(m, c) for c in corpus.CLASSES for m in corpus.MALAYSIA[c]]
    weights = [1 / r for r in range(1, 21)]
    lines = []
    for run in range(RUNS):
        rng, noise = random.Random(1000 + run), random.Random(9000 + run)
        pool = rng.sample(home, 40)
        phases = [pool[:20], rng.sample(away, 20) if scenario == "A" else pool[20:]]
        for day in range(1, DAYS + 1):
            for seq in range(PER_DAY):
                m, c = rng.choices(phases[day >= MOVE], weights)[0]
                cur = "MYR" if scenario == "A" and day >= MOVE else "KGS"
                text = corpus.render(rng, rng.randrange(4), m, cur)
                answer = noise.choice([k for k in corpus.CLASSES if k != c]) if noisy and noise.random() < 0.15 else c
                lines.append("\t".join(map(str, (run, day, seq, c, answer, text))))
    return lines


def one(job):
    sc, cond = job
    base = appcode.WORK / f"sim_{sc}_{cond}"
    src = base.with_suffix(".in")
    src.write_text("\n".join(events(sc, cond == "noisy")), encoding="utf-8", newline="\n")
    java_cond = "full" if cond == "noisy" else cond
    appcode.java("simulate", java_cond, src, base.with_suffix(".tx"), base.with_suffix(".day"))
    read = lambda s: [l.split("\t") for l in base.with_suffix(s).read_text(encoding="utf-8").split("\n") if l]
    tx, day = read(".tx"), np.array(read(".day"), dtype=float)
    shape = (RUNS, DAYS, PER_DAY)
    prompt = np.array([int(r[2]) for r in tx]).reshape(shape)
    stale = np.array([int(r[3]) for r in tx]).reshape(shape)
    wrong = np.array([appcode.label(r[5]) != r[4] for r in tx]).reshape(shape)
    both = np.array([r[3] == "1" and appcode.label(r[5]) != r[4] for r in tx]).reshape(shape)
    grid = day.reshape(RUNS, DAYS, 6)

    def stat(v):
        return dict(mean=float(np.mean(v)), lo=float(np.percentile(v, 2.5)), hi=float(np.percentile(v, 97.5)))

    cut = lambda a, w: 100 * a[:, w[0] - 1:w[1]].mean((1, 2))
    out = dict(prompt={k: stat(cut(prompt, w)) for k, w in WINDOWS.items()},
               wrong={"1-60": stat(cut(wrong, (1, 60))), "61-180": stat(cut(wrong, (61, 180)))},
               prompts_after_move=stat(prompt[:, 60:].sum((1, 2))),
               stale_matches=stat(stale.sum((1, 2))), stale_wrong=stat(both.sum((1, 2))),
               rules={str(d): stat(grid[:, d - 1, 2]) for d in (30, 60, 90, 120, 125, 180)},
               rules_max=float(grid[:, :, 2].max()), expired=stat(grid[:, -1, 3]),
               offers=stat(grid[:, -1, 4]), resets=stat(grid[:, -1, 5]))
    curves = dict(prompt=100 * prompt.mean(2), rules=grid[:, :, 2])
    return sc, cond, out, curves


def main():
    appcode.OUT.mkdir(parents=True, exist_ok=True)
    appcode.java("lru", appcode.OUT / "lru.json")
    with ThreadPoolExecutor(7) as ex:
        done = list(ex.map(one, [(s, c) for s in COND for c in COND[s]]))
    res = {s: {c: o for sc, c, o, _ in done if sc == s} for s in COND}
    (appcode.OUT / "simulation.json").write_text(json.dumps(res, indent=1), encoding="utf-8")
    np.savez_compressed(appcode.OUT / "simulation_curves.npz",
                        **{f"{s}_{c}_{k}": v.astype("float32") for s, c, _, cv in done for k, v in cv.items()})


if __name__ == "__main__":
    appcode.compile_app()
    main()

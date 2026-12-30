"""Figures 1-3. Figures 2 and 3 are drawn only from the files in results/."""
import json, pathlib
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np

HERE = pathlib.Path(__file__).resolve().parent
OUT = HERE / "figures"
BLUE, ORANGE, AQUA, INK, MUTED, GRID, AXIS = "#257de0", "#f47230", "#00b894", "#191919", "#666666", "#e7e7e7", "#c2c2c2"
plt.rcParams.update({"font.size": 9, "axes.edgecolor": AXIS, "axes.labelcolor": MUTED, "text.color": INK,
                     "xtick.color": MUTED, "ytick.color": MUTED, "axes.spines.top": False, "axes.spines.right": False,
                     "axes.titlesize": 10, "axes.titlelocation": "left", "axes.axisbelow": True, "legend.frameon": False})
load = lambda v, n: json.loads((HERE / "results" / v / n).read_text(encoding="utf-8"))


def save(fig, name):
    OUT.mkdir(exist_ok=True)
    fig.savefig(OUT / f"{name}.png", dpi=300)
    fig.savefig(OUT / f"{name}.pdf", metadata={"CreationDate": None})


def transfers():
    # Totals of the 14 MBank alerts S01-S14 as listed in Section 3.1 of the paper.
    spent, internal = 3145, 1700 + 1000
    fig, ax = plt.subplots(figsize=(7, 2.3), layout="constrained")
    ax.barh([1, 0], [spent, spent], 0.5, color=BLUE, label="Real spending (12 payments)")
    ax.barh(1, internal, 0.5, left=spent, color=ORANGE, edgecolor="white", lw=1.5, label="Withdrawals from own savings jar (2)")
    ax.text(spent + internal + 60, 1, f"{spent + internal:,} KGS (+{100 * internal / spent:.1f}%)", va="center")
    ax.text(spent + 60, 0, f"{spent:,} KGS", va="center")
    ax.set(yticks=[1, 0], yticklabels=["No filtering", "Savings-jar\nwithdrawals excluded"], xlim=(0, 8000), ylim=(-0.45, 2.0),
           xlabel="Total recorded as spending (KGS)")
    ax.grid(axis="x", color=GRID, lw=0.7)
    ax.tick_params(length=0)
    ax.legend(loc="upper left", fontsize=8, ncols=2)
    save(fig, "fig1_internal_transfers")


def classification():
    r = load("patched", "nlp.json")
    fig, (a, b) = plt.subplots(1, 2, figsize=(9, 3.7), layout="constrained", width_ratios=[1.35, 1])
    names = ["S1\nkeyword\nrules", "S2\nnaive\nBayes", "S3\nword\nTF-IDF", "S4\n+ sanitizer", "S5\n+ char\nn-grams"]
    for k, (key, color, text) in enumerate([("stratified", BLUE, "Merchants seen in training (StratifiedKFold)"),
                                            ("group", ORANGE, "Unseen merchants (GroupKFold)")]):
        m = [r["table"][s][key]["mean"] for s in r["table"]]
        sd = [r["table"][s][key]["sd"] for s in r["table"]]
        x = np.arange(5) + (k - 0.5) * 0.36
        a.bar(x, m, 0.33, color=color, label=text)
        a.errorbar(x, m, sd, fmt="none", ecolor=INK, elinewidth=0.9, capsize=2.5)
        for xi, v, e in zip(x, m, sd):
            a.text(xi, v + e + 1.5, f"{v:.1f}", ha="center", fontsize=8)
    a.set(xticks=range(5), xticklabels=names, ylim=(0, 128), yticks=range(0, 101, 20), ylabel="Macro F1 (%)",
          title="(A) Seen and unseen merchants")
    a.grid(axis="y", color=GRID, lw=0.7)
    a.tick_params(length=0)
    a.legend(loc="upper left", fontsize=8, ncols=1)
    for y, k in enumerate(["S5-S4", "S5-S3", "S5-S1"]):
        d = r["bootstrap"][k]
        b.plot([d["lo"], d["hi"]], [y, y], color=BLUE, lw=2)
        b.plot(d["diff"], y, "o", color=BLUE, ms=8)
        b.text(d["diff"], y + 0.17, f"{d['diff']:+.1f} pp [{d['lo']:+.1f}, {d['hi']:+.1f}], p = {d['p_holm']:.3f}".replace("-", "\u2212"), ha="center", fontsize=8,
               bbox=dict(facecolor="white", edgecolor="none", pad=1.5))
    b.axvline(0, color=MUTED, lw=1, ls="--", zorder=0)
    b.set(yticks=range(3), yticklabels=["S5 vs S4", "S5 vs S3", "S5 vs S1"], ylim=(-0.5, 2.6), xlim=(-42, 40),
          xlabel="Difference in Macro F1, unseen merchants (pp)", title="(B) Merchant bootstrap, 95% CI")
    b.grid(axis="x", color=GRID, lw=0.7)
    b.tick_params(length=0)
    save(fig, "fig2_nlp_groupkfold")


def memory():
    c = {v: np.load(HERE / "results" / v / "simulation_curves.npz") for v in ("published", "patched")}
    day = np.arange(1, 181)
    smooth = lambda y: np.array([y[max(0, i - 4):i + 1].mean() for i in range(len(y))])
    fig, (a, b) = plt.subplots(1, 2, figsize=(9, 3.6), layout="constrained")
    a.plot(day, smooth(c["patched"]["A_none_prompt"].mean(0)), color=AQUA, lw=2, label="No memory")
    for v, color, text in (("published", ORANGE, "Rule memory, before correction"), ("patched", BLUE, "Rule memory, corrected")):
        band = np.percentile([smooth(y) for y in c[v]["A_full_prompt"]], [2.5, 97.5], axis=0)
        a.fill_between(day, *band, color=color, alpha=0.15, lw=0)
        a.plot(day, smooth(c[v]["A_full_prompt"].mean(0)), color=color, lw=2, label=text)
        rules = c[v]["B_full_rules"]
        b.fill_between(day, *np.percentile(rules, [2.5, 97.5], axis=0), color=color, alpha=0.15, lw=0)
        b.plot(day, rules.mean(0), color=color, lw=2, label=text)
    a.set(title="(A) Move abroad on day 61", ylabel="Payments that need a question (%)", ylim=(0, 125), yticks=range(0, 101, 20))
    b.set(title="(B) New merchants at home from day 61", ylabel="Active rules", ylim=(0, 50))
    for ax in (a, b):
        ax.axvline(60.5, ymax=0.76, color=MUTED, lw=1, ls=":")
        ax.set(xlabel="Day", xlim=(0, 181), xticks=range(0, 181, 30))
        ax.grid(axis="y", color=GRID, lw=0.7)
        ax.tick_params(length=0)
        ax.legend(loc="upper left", fontsize=8)
    b.axvline(120.5, ymax=0.76, color=MUTED, lw=1, ls=":")
    b.text(123, 34, "60 days after\nthe change", fontsize=8, color=MUTED)
    save(fig, "fig3_hitl_180day_sim")


transfers()
classification()
memory()

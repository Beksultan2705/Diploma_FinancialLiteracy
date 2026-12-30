# Experiments

Classification on seen and unseen merchants, and a 180-day test of the rule memory.
`PROTOCOL.md` was written before the first run and lists every later change.

The app's own Java code is tested: `PiiSanitizer`, `MerchantRuleManager` and the keyword rules
are compiled from `app/` with small Android stand-ins from `java/stubs`.

Run (needs Python 3.12+, a JDK 11+ in `JAVA_HOME`, and git history):

    pip install -r requirements.txt
    python run_all.py

| Output | Used for |
|---|---|
| `figures/fig1_internal_transfers.png` | Figure 1 (totals typed in from Section 3.1) |
| `results/patched/nlp.json` | Table 2, Figure 2 |
| `results/patched/simulation.json`, `results/published/simulation.json` | Table 3, Figure 3 |
| `results/*/corpus.csv` | the 1,152 alerts, raw and sanitized |
| `results/*/lru.json` | LRU check |
| `results/patched/bootstrap_check.json` | longer bootstrap for S5-S1 (exploratory) |

`published` is commit cf853d5, before three defects were fixed; `patched` is the fixed code.
In the paper and figures these are called "before correction" and "corrected" (commit b7116f0).
Seeds are fixed, so everything except `latency.json` repeats exactly.

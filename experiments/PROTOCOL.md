# Experiment protocol (fixed before the first run)

These experiments replace earlier results whose code and corpus were lost. They are a new
study, not a reconstruction: nothing here was tuned towards the earlier numbers. All results
are reported whatever they show. Any change made after the first run is listed at the end.

The code, corpus templates and merchant lists were written by an AI assistant (Claude,
Anthropic) at the first author's request.

## A. Transaction classification

**Corpus.** 64 real merchant names from Kyrgyzstan, 16 in each of 4 classes: Food, Transport,
Bills & Tax, Other. 18 alert templates in Russian, transliterated Russian, Kyrgyz/Russian and
English. Every merchant appears once in every template: 1,152 alerts. Templates, amounts,
cards and balances carry no class information. All personal details are invented.
"Other" is everything the app's keyword rules do not recognise (the app then asks the user).

**Systems.**
- S1: the app's own keyword rules, run from the Java source (`classifyQuickCategory`)
- S2: multinomial naive Bayes, word 1-2-gram counts, raw text
- S3: logistic regression (C = 2), word 1-2-gram sublinear TF-IDF, raw text
- S4: S3 on text cleaned by the app's own `PiiSanitizer`, run from the Java source
- S5: S4 plus character `char_wb` 3-5-grams

**Evaluation.** Macro F1. 10 repeats of 5-fold StratifiedKFold and of 5-fold GroupKFold by
merchant (shuffled, seeds 0-9). Tables give mean and SD over 50 folds.

**Main comparisons** under GroupKFold: S5-S1, S5-S3, S5-S4. Bootstrap over merchants
(within class, B = 2,000) on out-of-fold predictions averaged over repeats; percentile 95% CI,
two-sided p, Holm correction for 3 tests at 0.05.

**Secondary.** (1) S5 with both merchants and templates unseen (5 x 3 folds), which measures
the remaining template leakage. (2) S5 on 5 corpora generated with other seeds.

**Known bias.** The merchant list was written by someone who had read the S1 keywords. The
share of merchants that S1 covers is therefore reported and is not an estimate for real use.

## B. Rule memory

The app's real `MerchantRuleManager` runs against small Android stand-ins. The only change to
its source is that the system clock is replaced by a simulated clock.

50 runs, 180 days, 5 payments a day. In each phase a user has 20 merchants, chosen at random,
with Zipf (exponent 1) visit frequencies. All alerts come from one bank (4 templates). The app
asks the user when no learned rule matches and the keyword rules do not recognise the alert.
The app is opened once a day, after the last payment.

- Scenario A: on day 61 the user moves to Malaysia (20 new merchants, MYR).
- Scenario B: on day 61 the user switches to 20 other merchants at home.

Conditions: no memory; full manager (user accepts the first reset offer, declines later ones);
no reset; every reset offer accepted; noisy user (15% of answers wrong). Scenario B: no memory
and full manager.

Measures: prompt rate, share of payments in the wrong category, matches to rules learned
before the move, active rules, rules expired by TTL. The intervals are the 2.5-97.5 percentile
range over runs.

LRU check: 200 distinct merchants are taught one after another; at most the 150 most recently
used may remain.

## Changes after the first run

The protocol above was committed (766f301) before any result existed. The first run showed:

1. **Two defects and one flaw in the app.** (a) `P2P_NAME_PATTERN` treated "KGS." or "SPAR." as a
   surname with an initial. The currency was erased, so the amount was stored as 0, and
   upper-case merchant names were erased. (b) "karta" was missing from the stop words, so an
   alert whose merchant had been erased taught a rule for the word "karta", which then matched
   other merchants. (c) After a reset the app offered the reset again. All three were fixed, and
   every experiment is now run on both the published code (`results/published`, commit cf853d5)
   and the fixed code (`results/patched`). The design and the corpus did not change.
2. **Pooled scores.** GroupKFold gives test folds with unequal class sizes, which lowers the mean
   of per-fold Macro F1 even for S1, which is not trained. Macro F1 on pooled out-of-fold
   predictions is therefore reported as well; the bootstrap already used pooled predictions.
3. **Exploratory check** with StratifiedGroupKFold, which balances classes across folds.
4. The number of alerts whose amount could not be read is counted.
5. **Longer bootstrap (exploratory, 31 December 2026).** For S5-S1 the planned B = 2,000 bootstrap
   gave a 95% CI that just excludes 0 but p = 0.051: exactly 50 of 2,000 resamples were at or
   above 0, and the p-value adds 1 to that count. `bootstrap_check.py` repeats this comparison
   with B = 20,000 and five seeds (p = 0.042-0.045). The planned result stays the main one.

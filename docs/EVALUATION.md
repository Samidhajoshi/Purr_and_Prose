# Evaluation

How well the two intelligent parts of Purr & Prose work, how this was measured, and where the measurements
stop. Every number below comes from the scripts in `ml-service/evaluation/`, which you can re-run.

---

## A. Recommendation engine

### Data: real reading histories, not generated ones

**Source:** goodbooks-10k (Zajac, 2017; CC BY-SA 4.0). It holds 6 million 1–5★ ratings from 53,424 Goodreads
readers. `prepare_histories.py` maps its books onto our catalogue:

- **Mapping:** ISBN-10, then title + author, then a unique title that shares an author name.
- **Spot-check:** a manual check of the riskiest group (title-only matches) found 3 wrong matches, all fixed by
  requiring a shared author name.
- **Result:** **642 of 1,011 catalogue books** are matched, and **50,551 readers** have at least 10 ratings on them
  (median 35).

Why not generated users? If test histories are generated from "favourite genres", a genre-matching
recommender scores well by construction. Real readers are an independent test.

### Protocol (`evaluate_recommender.py`)

| Step | Choice | Reason |
|---|---|---|
| Readers | 990 **dev** readers (weight tuning only), 1,972 **test** readers (reported numbers) | No result below is tuned on the readers it is reported on |
| Split | Per reader, a random 20% of ratings is held out (seed 42) | goodbooks has no reliable timestamps, so the split is random rather than by time |
| Relevant | Held-out books rated 4★ or 5★ | "Would they have liked it?" |
| Leakage | Co-reading similarity and popularity use training ratings only | Held-out ratings never reach a model |
| Candidates | The 642 mapped books, minus the reader's training books | Unmapped books can never be relevant. Including them would penalise content methods (which recommend them) but not popularity or co-reading (which never do) |
| Onboarding | **Simulated:** favourite genres = the reader's top 3 liked genres; favourite authors = 2+ liked books | goodbooks has no onboarding answers |
| Uncertainty | 95% percentile bootstrap over readers; paired bootstrap for differences | Shows how much of a gap could be noise |

### Results (test readers, k = 10)

| Method | Precision@10 | Recall@10 | NDCG@10 | Coverage@10 |
|---|---|---|---|---|
| Popularity | 0.084 [0.078, 0.088] | 0.147 [0.138, 0.156] | 0.139 [0.130, 0.147] | 5.0% |
| Genre match | 0.088 [0.083, 0.092] | 0.159 [0.150, 0.167] | 0.153 [0.145, 0.161] | 25.9% |
| Content only (TF-IDF) | 0.105 [0.100, 0.111] | 0.202 [0.192, 0.212] | 0.209 [0.199, 0.220] | 93.8% |
| Preference only | 0.102 [0.097, 0.107] | 0.191 [0.182, 0.201] | 0.195 [0.185, 0.205] | 54.5% |
| History only | 0.153 [0.147, 0.159] | 0.291 [0.279, 0.302] | 0.284 [0.272, 0.295] | 54.2% |
| **Hybrid, spec weights** (0.30/0.25/0.35/0.10) | 0.138 [0.133, 0.144] | 0.262 [0.251, 0.272] | 0.262 [0.251, 0.272] | 79.8% |
| **Hybrid, tuned on dev** (0.30/0.00/0.60/0.10) | 0.157 [0.151, 0.163] | 0.299 [0.287, 0.310] | 0.290 [0.279, 0.301] | 65.1% |
| Hybrid spec + author cap 2 | 0.135 [0.130, 0.140] | 0.256 [0.246, 0.266] | 0.259 [0.248, 0.269] | 81.0% |
| Hybrid tuned + author cap 2 | 0.156 [0.150, 0.162] | 0.298 [0.287, 0.309] | 0.289 [0.278, 0.299] | 67.3% |
| Spec hybrid without content | 0.140 | 0.263 | 0.264 | 67.8% |
| Spec hybrid without preference | 0.153 | 0.289 | 0.284 | 72.3% |
| Spec hybrid without history | 0.102 | 0.191 | 0.198 | 90.7% |

Paired differences in NDCG@10 (95% CI):

| Comparison | Δ NDCG@10 |
|---|---|
| Hybrid (spec) − Genre match | **+0.109** [+0.099, +0.119] |
| Hybrid (tuned) − Genre match | **+0.137** [+0.127, +0.147] |
| Hybrid (tuned) − History only | +0.006 [+0.002, +0.010] |
| Hybrid (tuned) − Hybrid (spec) | +0.028 [+0.023, +0.033] |
| Author cap − no cap (tuned) | −0.001 [−0.004, +0.002] (no measurable cost) |

### What this means

1. **The hybrid clearly beats both baselines.** NDCG@10 rises by 70–90% over genre matching, with confidence
   intervals far apart. Popularity performs worst: the most popular books are usually already on a reader's shelf.
2. **Most of the gain comes from reading history** (co-reading neighbours plus interests learned from
   ratings). Removing history drops NDCG from 0.262 to 0.198; removing content or preference barely changes
   it. Content still adds a small but real amount on top of history (+0.006, confidence interval above 0), and
   it gives far broader catalogue coverage.
3. **Offline tuning sets the preference weight to 0.** That is expected here and is *not* evidence that
   onboarding is useless: the simulated favourites are derived from the same ratings as the history signal,
   so they add nothing new. Real onboarding answers matter most for **new users with no history**, the case
   this offline test cannot measure. The live service keeps the spec's starting weights
   (`WEIGHT_*` environment variables). Switching to the tuned weights is a product decision: they help readers
   with a history and may hurt brand-new ones.
4. **The reading-level signal is not evaluated offline.** goodbooks readers have no reading level, so the
   signal is neutral throughout this test.
5. **The author cap** (at most 2 books per author in a feed) was added after a live feed showed five Tolkien
   volumes in a row. It costs no measurable accuracy and raises coverage.

### Limitations

- **Popularity skew:** goodbooks contains the 10,000 *most-rated* Goodreads books, so its readers lean towards
  popular titles. Results may not hold for niche readers.
- **The 642 matched books only:** the other 369 are recommended by content and preference alone (they have no
  co-reading neighbours).
- **Ratings are not reading:** "rated 4★+" is a proxy for "would enjoy". Real users' DROPPED and
  WANT_TO_READ shelves are not present in the offline data.
- **No online test:** the only real check of usefulness is with actual users, for example click-through on
  recommendations or books added from the feed.

---

## B. Reading-level classifier

### Method

- **Text:** the book's own words, not its blurb. 143 catalogue books have public-domain full texts on Project
  Gutenberg (`gutenberg_texts.py`). The texts are matched through Gutenberg's catalogue file and downloaded from
  its official mirror, following its robot policy.
- **Sampling:** six windows of about 800 words, spread through the book, skipping front matter and endnotes.
- **Features per window:** average sentence length, average word length, syllables per word, share of 3+
  syllable words, share of 7+ letter words, vocabulary richness (MATTR), Flesch Reading Ease and
  Flesch–Kincaid grade. Each book uses the median value across windows.
- **Rule:** the spec's provisional bands (Flesch ≥ 70 Beginner, 50–69 Medium, < 50 Advanced). The cut points
  can be re-fitted from human labels and are saved as a versioned artifact.
- **Confidence** is a stated heuristic, not a probability. It is lowered by:
  - having only a description (capped at 0.35),
  - having little text,
  - a score near a band boundary,
  - windows disagreeing with each other,
  - verse or drama (capped at 0.25).

  The app labels confidence below 0.5 as "tentative".
- **Manual override:** an admin's level always wins. Later automatic runs are recorded for audit but not
  applied.

### Results against human labels

**Labels:** 50 books, each labelled independently by two people, who then agreed a final label. *Matilda* has
no usable text and was skipped, so n = 49: 40 full-text prose books and 9 with description only.

**Inter-rater agreement**, measured on the independent labels *before* the labellers settled their
disagreements: **69% exact, quadratic kappa 0.70.** That is the realistic ceiling for any classifier on
this task. (After the labellers agreed final labels, the second column was overwritten, so the script now
shows 100%. That figure is not informative.)

| Method (scored against the agreed labels) | n | Accuracy [95% CI] | Macro-F1 | Quadratic kappa |
|---|---|---|---|---|
| Provisional Flesch bands, description only | 9 | 22% [0–56%] | 0.15 | −0.10 |
| **Provisional Flesch bands, full text** | 40 | **65% [50–80%]** | 0.64 | 0.57 |
| Calibrated bands, leave-one-out, full text | 40 | 53% [38–68%] | 0.56 | 0.47 |
| Logistic regression (7 features), leave-one-out, full text | 40 | 70% [57–82%] | 0.69 | 0.68 |

Confusion matrix, provisional bands on full text (rows = human label):

| human \ predicted | BEGINNER | MEDIUM | ADVANCED |
|---|---|---|---|
| BEGINNER | 16 | 2 | 0 |
| MEDIUM | 9 | 7 | 0 |
| ADVANCED | 1 | 2 | 3 |

Predictions with confidence ≥ 0.5 were right 65% of the time (34 books); those below 0.5 were right 40%
of the time (15 books).

**Decisions**

- **Keep the provisional bands (70 / 50).** Re-fitted thresholds do worse under leave-one-out (53%), and they
  swung from 74 to 79.4 when only three labels changed. Forty books are too few to calibrate reliably, so
  no calibrated thresholds have been saved.
- **Keep the low confidence cap on descriptions.** At 22% accuracy and negative kappa, description-only
  levels are no better than chance. Showing them as "tentative", and ignoring them in strict filtering, is
  the honest choice.
- **Main error:** MEDIUM books predicted as BEGINNER (9 of 16). Flesch rewards short words and sentences, so
  it cannot see what makes *Treasure Island* or *The Murder of Roger Ackroyd* harder than *Peter Pan*:
  vocabulary range, period language, plot complexity.
- **Next step:** the 7-feature logistic regression is the strongest model (70%), but its confidence interval
  overlaps the simple rule's. Labelling about 100 books would show whether the difference is real before
  switching models.

### Catalogue-wide classification

Classifying the whole catalogue (classify-all, 1,014 books) produced:

| Text available | Books | Note |
|---|---|---|
| Full text (Gutenberg) | 143 | 126 prose, 10 drama, 7 verse (the last two capped at 0.25 confidence) |
| Description only | about 825 | average confidence about 0.15, shown as "tentative" |
| Too little text | 46 | left unclassified rather than guessed |

On the 143 full texts, the provisional bands predict **82 BEGINNER, 46 MEDIUM and 15 ADVANCED**. This is a
distribution, not an accuracy figure. It already suggests that the spec's bands (≥ 70 = Beginner) are set too
low for fiction: dialogue-heavy novels typically score 70–85 on the Flesch scale. That is the expected first
target for calibration once human labels exist.

Expected weaknesses to look for in the labelled results:

- **Flesch measures sentence length and syllables only.** *The Great Gatsby* scores Beginner (85% confident)
  because its words are short. Most readers would call it Medium, because the difficulty is in style, not vocabulary.
- **Long 19th-century sentences** push classics towards Advanced even when the vocabulary is plain.
- **Translations** are measured in the translation.
- **Descriptions** are marketing copy. Description-only levels are close to noise, which is why their
  confidence is capped low and why strict level filtering ignores levels below 0.5 confidence.

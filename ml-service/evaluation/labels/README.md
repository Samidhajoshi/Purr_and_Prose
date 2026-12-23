# Labelling reading levels

`reading_levels.csv` lists 50 books. Each one needs a **human** reading-level label so the classifier can be
checked and calibrated. Nothing in this folder is filled in automatically, and none of it should be.

## How to label

1. Open the `read_a_sample` link. For Gutenberg books, open the plain-text or HTML version and read **two
   passages of about a page each, one near the start and one from the middle**. For the other books, use a
   library copy or a preview if you can. If you only know the book from memory, say so in `notes`.
2. Write `BEGINNER`, `MEDIUM` or `ADVANCED` in `label`, using the rubric below.
3. Don't run the classifier or look at `evaluation/results/` until you have finished. Seeing its output first
   biases the labels towards it.
4. If you don't know the book well enough, leave `label` empty and write `skipped` in `notes`. Empty rows are
   ignored, and an honest gap is better than a guess.

**Second labeller (strongly recommended):** a classmate labels the same books independently in `second_label`,
without seeing your column. Their agreement with you is the realistic ceiling for any classifier. If two people
agree only 70% of the time, 90% accuracy from the classifier would be suspicious. Settle disagreements by
discussion afterwards, and put the agreed level in `label`.

## Rubric: judge the *language*, not the subject matter

| Level | Sentences | Vocabulary | Typical reader |
|---|---|---|---|
| **BEGINNER** | Mostly short and direct; dialogue-heavy; few nested clauses | Everyday words; unusual words explained by context | Confident readers aged about 8–12, or adults reading in a second language at intermediate level |
| **MEDIUM** | Mix of short and long; some subordinate clauses | Wider vocabulary, some literary or period words, rarely needs a dictionary | Typical teenage or adult reader of popular fiction |
| **ADVANCED** | Long, layered sentences; complex syntax; stream of consciousness or formal argument | Archaic, technical or abstract vocabulary; frequent rare words | Readers comfortable with dense literary, historical or philosophical prose |

Edge cases:
- **Simple language, heavy themes** (for example, *The Road*): label the language. Theme maturity is a different question.
- **Dialect or period English** (*Huckleberry Finn*): if it makes reading noticeably harder, move up one level and add a note.
- **Translations:** label the English text you read.

After labelling, run `python -m evaluation.evaluate_classifier` from `ml-service/`. If the results are
reasonable, run it again with `--save` to store calibrated thresholds.

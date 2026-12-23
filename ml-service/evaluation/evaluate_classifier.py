"""
Track B, steps 3–6 — evaluate the reading-level classifier against human labels.

Inputs
  evaluation/labels/reading_levels.csv  human labels (column `label`; optional `second_label` for agreement)
  data/gutenberg_matches.csv + data/texts/  full texts (gutenberg_texts.py); otherwise the description is used

Reports (only on books a human has labelled — nothing here invents ground truth)
  * Provisional Flesch bands (70 / 50): accuracy with 95% bootstrap CI, macro-F1, quadratic weighted kappa,
    confusion matrix — split by text source (full text vs description only)
  * Calibrated bands: thresholds re-fitted with leave-one-out cross-validation, so every book is predicted
    by cut points learned without it
  * Multi-feature logistic regression (LOOCV), as an exploratory comparison
  * Accuracy of high- vs low-confidence predictions (is the confidence score meaningful?)
  * Inter-rater agreement when `second_label` is filled in

With --save, cut points fitted on all labelled full-text prose books are written to
artifacts/level_thresholds.json, which the ML service loads at start-up.
"""
from __future__ import annotations

import argparse
import json
import sys
from collections import Counter
from datetime import date
from pathlib import Path

import numpy as np
import pandas as pd

ML_ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ML_ROOT))
from app.classifier import ReadingLevelClassifier, TextSample  # noqa: E402
from app.domain import LEVELS  # noqa: E402
from evaluation.metrics import bootstrap_ci, confusion_matrix, macro_f1, quadratic_weighted_kappa  # noqa: E402

LABELS = Path(__file__).resolve().parent / "labels" / "reading_levels.csv"
RESULTS = Path(__file__).resolve().parent / "results"
MATCHES = ML_ROOT / "data" / "gutenberg_matches.csv"
TEXTS = ML_ROOT / "data" / "texts"
SEED_FILE = ML_ROOT.parent / "database" / "seed" / "catalogue.json"
ARTIFACT = ML_ROOT / "artifacts" / "level_thresholds.json"
FEATURES = ["flesch_reading_ease", "flesch_kincaid_grade", "avg_sentence_length", "avg_word_length",
            "polysyllable_ratio", "long_word_ratio", "vocabulary_richness"]


def samples_for(keys: list[str]) -> dict[str, TextSample]:
    """Full text when we have it, otherwise the catalogue description."""
    catalogue = {b["olWorkId"]: b for b in json.loads(SEED_FILE.read_text(encoding="utf-8"))}
    forms = pd.read_csv(MATCHES).set_index("book_key")["form"].to_dict() if MATCHES.exists() else {}
    out = {}
    for k in keys:
        path = TEXTS / f"{k}.txt"
        if path.exists():
            out[k] = TextSample(path.read_text(encoding="utf-8", errors="replace"), "FULL_TEXT_EXTRACT", forms.get(k, "PROSE"))
        elif catalogue.get(k, {}).get("description"):
            out[k] = TextSample(catalogue[k]["description"], "DESCRIPTION")
    return out


def report(name: str, truth: list[str], pred: list[str]) -> dict:
    correct = [float(t == p) for t, p in zip(truth, pred)]
    lo, hi = bootstrap_ci(correct) if correct else (float("nan"), float("nan"))
    m = confusion_matrix(truth, pred, LEVELS)
    res = {"n": len(truth), "accuracy": float(np.mean(correct)) if correct else float("nan"), "accuracy_ci95": [lo, hi],
           "macro_f1": macro_f1(truth, pred, LEVELS), "quadratic_kappa": quadratic_weighted_kappa(truth, pred, LEVELS),
           "confusion_matrix": {"labels": list(LEVELS), "rows_are_human_labels": m.tolist()}}
    print(f"\n### {name}  (n={len(truth)})")
    print(f"accuracy {res['accuracy']:.2f} [95% CI {lo:.2f}–{hi:.2f}] · macro-F1 {res['macro_f1']:.2f} · "
          f"quadratic kappa {res['quadratic_kappa']:.2f}")
    print("| human \\ predicted | " + " | ".join(LEVELS) + " |\n|---|---|---|---|")
    for lvl, row in zip(LEVELS, m):
        print(f"| {lvl} | " + " | ".join(str(x) for x in row) + " |")
    return res


def loocv_thresholds(scores: list[float], labels: list[str]) -> list[str]:
    preds = []
    for i in range(len(scores)):
        rest_s, rest_l = scores[:i] + scores[i + 1:], labels[:i] + labels[i + 1:]
        preds.append(ReadingLevelClassifier(ReadingLevelClassifier.fit_thresholds(rest_s, rest_l)).level_for(scores[i]))
    return preds


def loocv_logistic(x: np.ndarray, labels: list[str]) -> list[str] | None:
    from sklearn.linear_model import LogisticRegression
    from sklearn.model_selection import LeaveOneOut, cross_val_predict
    from sklearn.pipeline import make_pipeline
    from sklearn.preprocessing import StandardScaler

    if min(Counter(labels).values()) < 2 or len(set(labels)) < 2:
        return None
    import warnings
    model = make_pipeline(StandardScaler(), LogisticRegression(C=0.5, max_iter=2000))
    with warnings.catch_warnings():  # scikit-learn >= 1.10 renames C to alpha; C still works across versions
        warnings.simplefilter("ignore", FutureWarning)
        return list(cross_val_predict(model, x, np.array(labels), cv=LeaveOneOut()))


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--save", action="store_true", help="write calibrated thresholds to artifacts/")
    args = ap.parse_args()
    clf = ReadingLevelClassifier()

    labels = pd.read_csv(LABELS, dtype=str).fillna("")
    labels["label"] = labels["label"].str.strip().str.upper()
    labelled = labels[labels["label"].isin(LEVELS)]
    bad = labels[(labels["label"] != "") & ~labels["label"].isin(LEVELS)]
    if len(bad):
        print(f"Ignoring {len(bad)} rows with labels other than {LEVELS}: {bad['title'].tolist()}")

    if labelled.empty:
        print(f"No human labels yet in {LABELS.relative_to(ML_ROOT)} — accuracy cannot be measured.\n"
              "Prediction distribution on all Gutenberg texts (NOT an accuracy figure):")
        keys = pd.read_csv(MATCHES)["book_key"].tolist()
        preds = {k: clf.classify(s) for k, s in samples_for(keys).items()}
        counts = Counter((p.level, "high" if p.confidence >= 0.5 else "low") for p in preds.values() if p)
        for lvl in LEVELS:
            print(f"  {lvl:<9} high-confidence {counts[(lvl, 'high')]:>3}   low-confidence {counts[(lvl, 'low')]:>3}")
        return

    samples = samples_for(labelled["book_key"].tolist())
    rows = []
    for r in labelled.itertuples():
        s = samples.get(r.book_key)
        p = clf.classify(s) if s else None
        if p is None:
            print(f"  (no text at all for {r.title}; skipped)")
            continue
        rows.append({"key": r.book_key, "title": r.title, "label": r.label, "second": r.second_label.strip().upper(),
                     "pred": p.level, "conf": p.confidence, "source": p.text_source, "form": s.form,
                     **{f: p.features[f] for f in FEATURES}})
    df = pd.DataFrame(rows)
    out: dict = {"labelled_books": len(df), "label_distribution": Counter(df["label"]), "date": date.today().isoformat()}

    print(f"Labelled books with text: {len(df)} — labels {dict(Counter(df['label']))}; "
          f"sources {dict(Counter(df['source']))}")

    # ---- inter-rater agreement -----------------------------------------------------------------------------
    both = df[df["second"].isin(LEVELS)]
    if len(both) >= 5:
        agree = float((both["label"] == both["second"]).mean())
        kappa = quadratic_weighted_kappa(both["label"].tolist(), both["second"].tolist(), LEVELS)
        out["inter_rater"] = {"n": len(both), "exact_agreement": agree, "quadratic_kappa": kappa}
        print(f"\nInter-rater agreement on {len(both)} books: {agree:.0%} exact, quadratic kappa {kappa:.2f} "
              "(the ceiling for any classifier)")

    # ---- provisional bands -----------------------------------------------------------------------------------
    out["provisional_all"] = report("Provisional Flesch bands — all labelled books", df["label"].tolist(), df["pred"].tolist())
    for source, g in df.groupby("source"):
        out[f"provisional_{source.lower()}"] = report(f"Provisional bands — {source}", g["label"].tolist(), g["pred"].tolist())

    hi, lo = df[df["conf"] >= 0.5], df[df["conf"] < 0.5]
    out["by_confidence"] = {"high": {"n": len(hi), "accuracy": float((hi["label"] == hi["pred"]).mean()) if len(hi) else None},
                            "low": {"n": len(lo), "accuracy": float((lo["label"] == lo["pred"]).mean()) if len(lo) else None}}
    print(f"\nConfidence >= 0.5: {len(hi)} books, accuracy {out['by_confidence']['high']['accuracy']}; "
          f"< 0.5: {len(lo)} books, accuracy {out['by_confidence']['low']['accuracy']}")

    # ---- calibrated (full-text prose only: the books the formula is meant for) -------------------------------
    prose = df[(df["source"] == "FULL_TEXT_EXTRACT") & (df["form"] == "PROSE")]
    if len(prose) >= 10:
        s, l = prose["flesch_reading_ease"].tolist(), prose["label"].tolist()
        out["provisional_prose"] = report("Provisional bands — full-text prose", l, prose["pred"].tolist())
        out["calibrated_loocv"] = report("Calibrated bands, leave-one-out — full-text prose", l, loocv_thresholds(s, l))
        lr = loocv_logistic(prose[FEATURES].to_numpy(), l)
        if lr:
            out["logistic_loocv"] = report("Logistic regression on 7 features, leave-one-out — full-text prose", l, lr)
        fitted = ReadingLevelClassifier.fit_thresholds(s, l)
        out["calibrated_thresholds_all_data"] = fitted
        print(f"\nThresholds fitted on all {len(prose)} prose books: BEGINNER >= {fitted[0]}, MEDIUM >= {fitted[1]} "
              f"(provisional 70 / 50)")
        if args.save:
            version = f"flesch-calibrated-{date.today():%Y%m%d}-n{len(prose)}"
            ReadingLevelClassifier(fitted, version).save(ARTIFACT, labelled_books=len(prose),
                                                         loocv_accuracy=out["calibrated_loocv"]["accuracy"])
            print(f"Saved {ARTIFACT.relative_to(ML_ROOT)} as model version {version}")
    else:
        print(f"\nOnly {len(prose)} labelled full-text prose books — need >= 10 before calibrating.")

    RESULTS.mkdir(exist_ok=True)
    df[["title", "label", "second", "pred", "conf", "source", "form", "flesch_reading_ease"]] \
        .sort_values("flesch_reading_ease").to_csv(RESULTS / "classifier_predictions.csv", index=False)
    (RESULTS / "classifier.json").write_text(json.dumps(out, indent=2, default=lambda o: dict(o)), encoding="utf-8")
    print("\nSaved evaluation/results/classifier.json and classifier_predictions.csv")


if __name__ == "__main__":
    main()

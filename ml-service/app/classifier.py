"""
Reading-level classification: BEGINNER / MEDIUM / ADVANCED from readability of the book's own text.

Rule (spec, provisional): Flesch Reading Ease >= 70 Beginner, 50–69 Medium, < 50 Advanced.
The cut points are parameters: `fit_thresholds` re-learns them from human-labelled books
(evaluation/evaluate_classifier.py), and the result is saved as a versioned artifact.

Confidence is a transparent heuristic in [0, 1], NOT a calibrated probability. It is the product of
  * source cap   — full text 1.0, a representative extract 0.8, the publisher description 0.35
  * amount       — fewer than ~4,000 words of text lowers it
  * margin       — a Flesch score close to a cut point is ambiguous
  * agreement    — share of the book's sample windows that land on the same level
  * form         — verse and drama break sentence-based formulas, so they are capped at 0.25
A score below 0.5 is shown as "tentative" in the app.

Known weaknesses (see docs/EVALUATION.md): Flesch counts sentence length and syllables only, so it rates
long-sentenced 19th-century prose as hard and terse but conceptually dense writing as easy; translated
books are measured in the translation; syllable counting is heuristic.
"""
from __future__ import annotations

import json
from collections import Counter
from dataclasses import dataclass, field
from pathlib import Path

import numpy as np

from app.domain import LEVELS
from app.feature_extractor import ReadabilityFeatures, readability_features, sample_windows, strip_gutenberg_boilerplate

DEFAULT_THRESHOLDS = (70.0, 50.0)  # (lowest Flesch for BEGINNER, lowest Flesch for MEDIUM)
DEFAULT_MODEL_VERSION = "flesch-bands-1.0"

TEXT_SOURCES = ("FULL_TEXT_EXTRACT", "SAMPLE", "DESCRIPTION")
SOURCE_CAP = {"FULL_TEXT_EXTRACT": 1.0, "SAMPLE": 0.8, "DESCRIPTION": 0.35}
NON_PROSE_CAP = 0.25
FULL_CONFIDENCE_WORDS = 4000
MIN_WORDS = 30


@dataclass(frozen=True)
class TextSample:
    text: str
    source: str  # one of TEXT_SOURCES
    form: str = "PROSE"  # PROSE | VERSE | DRAMA


@dataclass
class LevelPrediction:
    level: str
    confidence: float
    model_version: str
    text_source: str
    sample_word_count: int
    flesch_reading_ease: float
    features: dict
    notes: list[str] = field(default_factory=list)
    method: str = "AUTOMATIC"


class ReadingLevelClassifier:
    def __init__(self, thresholds: tuple[float, float] = DEFAULT_THRESHOLDS, model_version: str = DEFAULT_MODEL_VERSION):
        beginner_min, medium_min = thresholds
        if beginner_min <= medium_min:
            raise ValueError("BEGINNER threshold must be above the MEDIUM threshold")
        self.thresholds = (float(beginner_min), float(medium_min))
        self.model_version = model_version

    # ----------------------------------------------------------------------------------------- persistence

    @classmethod
    def load(cls, path: Path | None) -> "ReadingLevelClassifier":
        """Calibrated thresholds if an artifact exists, otherwise the spec's provisional bands."""
        if path and Path(path).exists():
            data = json.loads(Path(path).read_text(encoding="utf-8"))
            return cls(tuple(data["thresholds"]), data["model_version"])
        return cls()

    def save(self, path: Path, **metadata) -> None:
        Path(path).parent.mkdir(parents=True, exist_ok=True)
        Path(path).write_text(json.dumps({"thresholds": list(self.thresholds), "model_version": self.model_version,
                                          **metadata}, indent=2), encoding="utf-8")

    # ----------------------------------------------------------------------------------------- prediction

    def level_for(self, flesch: float) -> str:
        beginner_min, medium_min = self.thresholds
        if flesch >= beginner_min:
            return "BEGINNER"
        return "MEDIUM" if flesch >= medium_min else "ADVANCED"

    def classify(self, sample: TextSample) -> LevelPrediction | None:
        """None when there is no usable prose at all (the book stays 'not yet classified')."""
        if sample.source not in TEXT_SOURCES:
            raise ValueError(f"unknown text source {sample.source}")
        text = strip_gutenberg_boilerplate(sample.text) if sample.source == "FULL_TEXT_EXTRACT" else sample.text
        windows = sample_windows(text) if sample.source != "DESCRIPTION" else [text]
        per_window = [f for f in (readability_features(w) for w in windows) if f and f.word_count >= MIN_WORDS]
        if not per_window:
            return None

        features = _median_features(per_window)
        flesch = features["flesch_reading_ease"]
        level = self.level_for(flesch)
        words = sum(f.word_count for f in per_window)
        notes: list[str] = []

        cap = SOURCE_CAP[sample.source]
        if sample.source == "DESCRIPTION":
            notes.append("Measured on the book description only, not the book's own text.")
        if sample.form != "PROSE":
            cap = min(cap, NON_PROSE_CAP)
            notes.append(f"{sample.form.title()}: sentence-based readability formulas are unreliable here.")
        amount = min(1.0, 0.4 + 0.6 * words / FULL_CONFIDENCE_WORDS)
        if words < 300:
            notes.append(f"Only {words} words of text were available.")
        distance = min(abs(flesch - t) for t in self.thresholds)
        margin = 0.5 + 0.5 * min(1.0, distance / 10.0)
        votes = Counter(self.level_for(f.flesch_reading_ease) for f in per_window)
        agreement = votes[level] / len(per_window)
        if len(per_window) > 1 and agreement < 0.67:
            notes.append("Different parts of the book read at different levels.")

        return LevelPrediction(
            level=level,
            confidence=round(cap * amount * margin * agreement, 3),
            model_version=self.model_version,
            text_source=sample.source,
            sample_word_count=words,
            flesch_reading_ease=round(flesch, 2),
            features={**features, "windows": len(per_window), "window_levels": dict(votes)},
            notes=notes,
        )

    # ----------------------------------------------------------------------------------------- calibration

    @staticmethod
    def fit_thresholds(flesch_scores: list[float], labels: list[str],
                       prior: tuple[float, float] = DEFAULT_THRESHOLDS) -> tuple[float, float]:
        """
        Cut points that maximise accuracy on labelled books (exhaustive search over midpoints between
        observed scores). Ties go to the pair closest to the prior bands, so small label sets move the
        thresholds only as far as the evidence requires.
        """
        scores = np.asarray(flesch_scores, dtype=float)
        if len(scores) == 0:
            return prior
        s = np.unique(np.round(scores, 2))
        cuts = np.concatenate([[s[0] - 1], (s[:-1] + s[1:]) / 2, [s[-1] + 1]])
        y = np.array([LEVELS.index(l) for l in labels])
        best, best_key = prior, None
        for hi in cuts:
            for lo in cuts[cuts < hi]:
                pred = np.where(scores >= hi, 0, np.where(scores >= lo, 1, 2))
                key = ((pred == y).mean(), -(abs(hi - prior[0]) + abs(lo - prior[1])))
                if best_key is None or key > best_key:
                    best, best_key = (float(round(hi, 2)), float(round(lo, 2))), key
        return best


def _median_features(per_window: list[ReadabilityFeatures]) -> dict:
    """Median across windows: one unusual passage (a letter, a song) should not decide the level."""
    dicts = [f.as_dict() for f in per_window]
    out = {k: round(float(np.median([d[k] for d in dicts])), 4) for k in dicts[0] if k not in ("word_count", "sentence_count")}
    out["word_count"] = int(sum(d["word_count"] for d in dicts))
    out["sentence_count"] = int(sum(d["sentence_count"] for d in dicts))
    return out

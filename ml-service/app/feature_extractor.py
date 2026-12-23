"""
Feature extraction.

Two unrelated jobs live here because both turn raw book data into numbers:
  * book_text()            — the text a book contributes to the TF-IDF content index (similarity.py)
  * readability_features() — readability metrics of a text sample (classifier.py)
"""
from __future__ import annotations

import re
from dataclasses import asdict, dataclass

import numpy as np

from app.domain import Book

# ---------------------------------------------------------------------------------------------------- content


def book_text(book: Book) -> str:
    """Title + description. Genres and authors are separate blocks in the index, not mixed into the text."""
    return f"{book.title}. {book.description or ''}".strip()


# ---------------------------------------------------------------------------------------------------- readability

_WS = re.compile(r"\s+")
_WORD = re.compile(r"[A-Za-z]+(?:['’][A-Za-z]+)?")
_SENTENCE_END = re.compile(r"(?<=[.!?])[\"'”’)\]]*\s+(?=[\"'“‘(\[]?[A-Z0-9])")
_ABBREVIATIONS = re.compile(r"\b(Mr|Mrs|Ms|Dr|St|Jr|Sr|Prof|Capt|Col|Gen|Lt|Rev|Hon|vs|etc|No)\.", re.I)
_SYLLABLE_GROUP = re.compile(r"[aeiouy]+")

# Gutenberg plain-text files wrap the book in licence boilerplate.
_PG_START = re.compile(r"\*\*\*\s*START OF (?:THE|THIS) PROJECT GUTENBERG EBOOK[^*]*\*\*\*", re.I)
_PG_END = re.compile(r"\*\*\*\s*END OF (?:THE|THIS) PROJECT GUTENBERG EBOOK", re.I)


def strip_gutenberg_boilerplate(text: str) -> str:
    start = _PG_START.search(text)
    if start:
        text = text[start.end():]
    end = _PG_END.search(text)
    if end:
        text = text[: end.start()]
    return text


def count_syllables(word: str) -> int:
    """Vowel-group heuristic with silent-e handling. Same approach (and similar error) as most readability tools."""
    w = word.lower().strip("'’")
    if len(w) <= 3:
        return 1
    if w.endswith("e") and not w.endswith(("le", "ee", "ye")):
        w = w[:-1]
    if w.endswith("ed") and len(w) > 4 and w[-3] not in "td":
        w = w[:-2]
    return max(1, len(_SYLLABLE_GROUP.findall(w)))


def split_sentences(text: str) -> list[str]:
    protected = _ABBREVIATIONS.sub(lambda m: m.group(0).replace(".", "§"), _WS.sub(" ", text))
    return [s.replace("§", ".") for s in _SENTENCE_END.split(protected) if _WORD.search(s)]


def moving_average_ttr(words: list[str], window: int = 100) -> float:
    """Type-token ratio averaged over sliding windows, so it does not shrink as samples get longer (MATTR)."""
    if len(words) < window:
        return len(set(words)) / max(1, len(words))
    ratios = [len(set(words[i : i + window])) / window for i in range(0, len(words) - window + 1, window // 2)]
    return float(np.mean(ratios))


@dataclass(frozen=True)
class ReadabilityFeatures:
    word_count: int
    sentence_count: int
    avg_sentence_length: float  # words per sentence
    avg_word_length: float  # letters per word
    avg_syllables_per_word: float
    polysyllable_ratio: float  # words with 3+ syllables (the "difficult word" proxy used by Gunning fog)
    long_word_ratio: float  # words with 7+ letters
    vocabulary_richness: float  # MATTR over 100-word windows
    flesch_reading_ease: float
    flesch_kincaid_grade: float

    def as_dict(self) -> dict:
        return {k: round(v, 4) if isinstance(v, float) else v for k, v in asdict(self).items()}


def readability_features(text: str) -> ReadabilityFeatures | None:
    """Features of one text sample. Returns None when there is no usable prose."""
    sentences = split_sentences(text)
    words = [w for s in sentences for w in _WORD.findall(s)]
    if not words or not sentences:
        return None
    syllables = np.array([count_syllables(w) for w in words])
    letters = np.array([len(w.replace("'", "").replace("’", "")) for w in words])
    n_words, n_sent = len(words), len(sentences)
    wps = n_words / n_sent
    spw = float(syllables.mean())
    return ReadabilityFeatures(
        word_count=n_words,
        sentence_count=n_sent,
        avg_sentence_length=wps,
        avg_word_length=float(letters.mean()),
        avg_syllables_per_word=spw,
        polysyllable_ratio=float((syllables >= 3).mean()),
        long_word_ratio=float((letters >= 7).mean()),
        vocabulary_richness=moving_average_ttr([w.lower() for w in words]),
        flesch_reading_ease=206.835 - 1.015 * wps - 84.6 * spw,
        flesch_kincaid_grade=0.39 * wps + 11.8 * spw - 15.59,
    )


def sample_windows(text: str, n_windows: int = 6, window_words: int = 800, skip_fraction: float = 0.05) -> list[str]:
    """
    Evenly spaced word windows from a long text, skipping the first and last few percent (front matter,
    tables of contents, endnotes). Several windows let the classifier measure how *consistent* the prose is.
    """
    tokens = text.split()
    usable = tokens[int(len(tokens) * skip_fraction) : int(len(tokens) * (1 - skip_fraction))]
    if len(usable) <= window_words:
        return [" ".join(usable)] if usable else []
    starts = np.linspace(0, len(usable) - window_words, n_windows).astype(int)
    windows = []
    for s in starts:
        chunk = " ".join(usable[s : s + window_words])
        # start and end on sentence boundaries so the first/last sentences are not fragments
        first = re.search(r"[.!?][\"'”’]?\s+(?=[A-Z\"“])", chunk)
        if first and first.end() < len(chunk) // 4:
            chunk = chunk[first.end():]
        last = max(chunk.rfind(". "), chunk.rfind("? "), chunk.rfind("! "))
        if last > len(chunk) * 3 // 4:
            chunk = chunk[: last + 1]
        windows.append(chunk)
    return windows

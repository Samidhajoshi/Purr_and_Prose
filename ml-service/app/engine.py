"""
The in-memory engine the API serves from: catalogue, content index, co-reading index, recommender, classifier.

Built at start-up and rebuilt on POST /index/rebuild (after a catalogue load or a reading-level change).
A rebuild constructs a new Engine and swaps the reference, so requests in flight keep a consistent snapshot.
"""
from __future__ import annotations

import csv
import logging
import threading
from collections.abc import Callable
from pathlib import Path

from app.catalogue import GENRE_NAMES, books_from_mysql
from app.classifier import LevelPrediction, ReadingLevelClassifier, TextSample
from app.config import Settings
from app.domain import Book, BookId
from app.recommender import HybridRecommender, Weights
from app.similarity import ContentIndex, CoReadIndex

log = logging.getLogger(__name__)


class Engine:
    def __init__(self, books: list[Book], ol_keys: dict[BookId, str], settings: Settings):
        self.books = {b.id: b for b in books}
        self.ol_keys = ol_keys
        self.settings = settings
        self.content = ContentIndex(books)
        self.coread = self._load_coread(settings.artifacts_dir / "coread_neighbours.csv")
        self.recommender = HybridRecommender(
            books, self.content, self.coread, genre_names=GENRE_NAMES,
            weights=Weights(settings.weight_content, settings.weight_preference,
                            settings.weight_history, settings.weight_level))
        self.classifier = ReadingLevelClassifier.load(settings.artifacts_dir / "level_thresholds.json")
        self.forms = self._load_forms(settings.gutenberg_matches)
        log.info("Engine ready: %d books, co-reading for %d, classifier %s", len(books),
                 self.coread.coverage if self.coread else 0, self.classifier.model_version)

    def _load_coread(self, path: Path) -> CoReadIndex | None:
        if not path.exists():
            log.warning("No %s — the history signal will use learned genre/author interest only", path.name)
            return None
        by_ol = {ol: book_id for book_id, ol in self.ol_keys.items()}
        with path.open(encoding="utf-8") as f:
            triplets = [(by_ol.get(r["book_key"]), by_ol.get(r["neighbour_key"]), float(r["similarity"]))
                        for r in csv.DictReader(f)]
        return CoReadIndex.from_triplets(self.content.ids, triplets)

    @staticmethod
    def _load_forms(path: Path) -> dict[str, str]:
        if not path.exists():
            return {}
        with path.open(encoding="utf-8") as f:
            return {r["book_key"]: r["form"] for r in csv.DictReader(f)}

    def text_sample(self, book_id: BookId) -> TextSample | None:
        """Best available text: a public-domain full text, otherwise the description."""
        ol = self.ol_keys.get(book_id)
        if ol:
            path = self.settings.texts_dir / f"{ol}.txt"
            if path.exists():
                return TextSample(path.read_text(encoding="utf-8", errors="replace"), "FULL_TEXT_EXTRACT",
                                  self.forms.get(ol, "PROSE"))
        book = self.books.get(book_id)
        if book and book.description:
            return TextSample(book.description, "DESCRIPTION")
        return None

    def classify(self, book_id: BookId) -> LevelPrediction | None:
        sample = self.text_sample(book_id)
        return self.classifier.classify(sample) if sample else None


class EngineHolder:
    """Lazily builds the engine on first use; `rebuild` swaps in a fresh one."""

    def __init__(self, factory: Callable[[], Engine]):
        self._factory = factory
        self._engine: Engine | None = None
        self._lock = threading.Lock()

    def get(self) -> Engine:
        if self._engine is None:
            with self._lock:
                if self._engine is None:
                    self._engine = self._factory()
        return self._engine

    @property
    def current(self) -> Engine | None:
        return self._engine

    def rebuild(self) -> Engine:
        engine = self._factory()
        self._engine = engine
        return engine


def mysql_engine_factory(settings: Settings) -> Callable[[], Engine]:
    def build() -> Engine:
        books, ol_keys = books_from_mysql(settings)
        return Engine(books, ol_keys, settings)
    return build

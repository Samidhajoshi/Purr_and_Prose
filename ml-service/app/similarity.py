"""
Book-to-book similarity.

ContentIndex — TF-IDF + cosine similarity over what a book *is* (text, genres, authors).
CoReadIndex  — item-to-item similarity over who *reads* it (readers who liked X also liked Y).

Both produce a dense n×n matrix; with ~1k books that is ~4 MB and makes every query a vector operation.
For a catalogue above ~20k books, switch to sparse top-k neighbour lists.
"""
from __future__ import annotations

from collections.abc import Hashable, Iterable, Sequence

import numpy as np
from scipy import sparse
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.preprocessing import MultiLabelBinarizer, normalize

from app.domain import Book, BookId
from app.feature_extractor import book_text

# Share of the cosine contributed by each block. Because every block is L2-normalised and scaled by
# sqrt(weight), the cosine of two books is exactly the weighted sum of the per-block cosines.
DEFAULT_BLOCK_WEIGHTS = {"text": 0.6, "genres": 0.25, "authors": 0.15}


class _Indexed:
    def __init__(self, ids: Sequence[BookId]):
        self.ids = list(ids)
        self.position = {b: i for i, b in enumerate(self.ids)}

    def __len__(self) -> int:
        return len(self.ids)

    def positions(self, book_ids: Iterable[BookId]) -> np.ndarray:
        return np.array([self.position[b] for b in book_ids if b in self.position], dtype=int)


class ContentIndex(_Indexed):
    def __init__(self, books: Sequence[Book], block_weights: dict[str, float] | None = None):
        super().__init__([b.id for b in books])
        weights = block_weights or DEFAULT_BLOCK_WEIGHTS
        self.vectorizer = TfidfVectorizer(
            stop_words="english",
            sublinear_tf=True,  # 1 + log(tf): a word repeated ten times is not ten times as important
            ngram_range=(1, 2),
            min_df=2,  # drop terms used by a single book (names, typos) — they cannot link two books
            max_df=0.5,
            max_features=40_000,
        )
        text = self.vectorizer.fit_transform([book_text(b) for b in books])
        genres = MultiLabelBinarizer(sparse_output=True).fit_transform([b.genres for b in books])
        authors = MultiLabelBinarizer(sparse_output=True).fit_transform([[a.key for a in b.authors] for b in books])
        blocks = [normalize(m.astype(np.float64)) * np.sqrt(weights[name])
                  for name, m in (("text", text), ("genres", genres), ("authors", authors))]
        self.matrix = normalize(sparse.hstack(blocks).tocsr())
        self.similarity = (self.matrix @ self.matrix.T).toarray().astype(np.float32)
        np.fill_diagonal(self.similarity, 0.0)

    def top_terms(self, book_id: BookId, n: int = 8) -> list[str]:
        """Most characteristic words of a book — handy when checking why two books were judged similar."""
        vocab = self.vectorizer.get_feature_names_out()
        vec = self.matrix[self.position[book_id]].toarray().ravel()[: len(vocab)]  # text block comes first
        return [vocab[i] for i in np.argsort(vec)[::-1][:n] if vec[i] > 0]


class CoReadIndex(_Indexed):
    """
    Item-based collaborative filtering (Sarwar et al., 2001): cosine similarity between the columns of a
    reader × book matrix of positive ratings, pruned to each book's strongest neighbours.

    Built offline from reading histories (`from_ratings`) and shipped to the service as a neighbour list
    (`to_triplets` / `from_triplets`), keyed by Open Library work id so it survives database re-loads.
    """

    def __init__(self, book_ids: Sequence[BookId], similarity: np.ndarray):
        super().__init__(book_ids)
        if similarity.shape != (len(self.ids), len(self.ids)):
            raise ValueError("similarity matrix does not match the book list")
        self.similarity = similarity.astype(np.float32)

    @classmethod
    def from_ratings(cls, book_ids: Sequence[BookId], reader_book_pairs: Iterable[tuple[Hashable, BookId]],
                     neighbours: int = 50, shrinkage: float = 10.0) -> "CoReadIndex":
        """
        `reader_book_pairs`: (reader, book) for every book a reader liked.
        `shrinkage` damps similarities supported by only a few shared readers (sim * n / (n + shrinkage)).
        """
        position = {b: i for i, b in enumerate(book_ids)}
        readers: dict = {}
        rows, cols = [], []
        for reader, book in reader_book_pairs:
            if book in position:
                rows.append(readers.setdefault(reader, len(readers)))
                cols.append(position[book])
        n = len(position)
        x = sparse.csr_matrix((np.ones(len(rows), dtype=np.float32), (rows, cols)), shape=(len(readers), n))
        x.data[:] = 1.0  # the constructor sums duplicate (reader, book) pairs; we only need "liked it"

        common = (x.T @ x).toarray().astype(np.float32)  # co-reader counts
        counts = np.diag(common).copy()
        denom = np.sqrt(np.outer(counts, counts))
        with np.errstate(divide="ignore", invalid="ignore"):
            sim = np.where(denom > 0, common / denom, 0.0)
        sim *= common / (common + shrinkage)
        np.fill_diagonal(sim, 0.0)
        if neighbours and neighbours < n:
            cutoff = -np.partition(-sim, neighbours - 1, axis=1)[:, neighbours - 1 : neighbours]
            sim = np.where(sim >= cutoff, sim, 0.0)
        return cls(book_ids, sim)

    def to_triplets(self) -> list[tuple[BookId, BookId, float]]:
        rows, cols = np.nonzero(self.similarity)
        return [(self.ids[i], self.ids[j], round(float(self.similarity[i, j]), 5)) for i, j in zip(rows, cols)]

    @classmethod
    def from_triplets(cls, book_ids: Sequence[BookId], triplets: Iterable[tuple[BookId, BookId, float]]) -> "CoReadIndex":
        """Rebuild from a neighbour list; pairs involving books not in `book_ids` are ignored."""
        position = {b: i for i, b in enumerate(book_ids)}
        sim = np.zeros((len(position), len(position)), dtype=np.float32)
        for a, b, v in triplets:
            if a in position and b in position:
                sim[position[a], position[b]] = v
        return cls(book_ids, sim)

    @property
    def coverage(self) -> int:
        """Number of books that have at least one co-reading neighbour."""
        return int((self.similarity.sum(axis=1) > 0).sum())

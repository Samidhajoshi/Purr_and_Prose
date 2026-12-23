"""
Hybrid recommender: combines four signals into one ranking and explains every recommendation.

  content     TF-IDF cosine similarity to the books the user liked (minus similarity to ones they disliked)
  preference  match with the explicit onboarding choices: favourite genres, favourite authors, preferred length
  history     what the user's library implies: co-reading neighbours of their books (item-kNN) and the
              genre/author interests learned from ratings and statuses, with DROPPED and low ratings counting against
  level       compatibility of the book's reading level with the user's, weighted by classifier confidence

Every signal ends on a 0–1 scale before weighting. Content and history are raw sums/similarities whose
range differs per user, so they are min-max normalised over the candidate set. Preference and level are
already defined on 0–1 and are used as they are (min-max would turn "matches 1 of 3 genres" into 1.0 when
nothing better is available, which misstates the evidence).

Hard constraints (already-read, dropped, shelved, strict level) are applied before ranking, so excluded
books never consume normalisation range or result slots.
"""
from __future__ import annotations

import copy
from collections.abc import Iterable, Mapping, Sequence
from dataclasses import dataclass, field, replace

import numpy as np

from app.domain import LEVELS, Book, BookId, UserProfile, interaction_weight, length_band
from app.similarity import ContentIndex, CoReadIndex

SIGNALS = ("content", "preference", "history", "level")


@dataclass(frozen=True)
class Weights:
    content: float = 0.30
    preference: float = 0.25
    history: float = 0.35
    level: float = 0.10

    def as_dict(self) -> dict[str, float]:
        return {s: getattr(self, s) for s in SIGNALS}


@dataclass(frozen=True)
class Settings:
    exclude_read: bool = True
    exclude_dropped: bool = True
    exclude_shelved: bool = True  # WANT_TO_READ / CURRENTLY_READING are already on the user's shelves
    strict_level: bool = False  # drop books more than one level away (or below) when the level is known
    strict_level_min_confidence: float = 0.5
    content_top_k: int = 5  # a book is "similar to what you like" if close to a few liked books, not the average
    dislike_penalty: float = 0.5
    history_mix: tuple[float, float] = (0.6, 0.4)  # (co-reading, learned genre/author interest)
    preference_mix: tuple[float, float, float] = (0.55, 0.35, 0.10)  # (genres, authors, length)
    popularity_tiebreak: float = 0.02  # orders cold-start users' results; too small to override real signals
    max_per_author: int = 2  # diversity: a feed of five Tolkien volumes is accurate but useless (0 = no cap)


@dataclass
class Reason:
    signal: str
    text: str
    contribution: float
    evidence_book_id: BookId | None = None


@dataclass
class Recommendation:
    book_id: BookId
    score: float
    signals: dict[str, float]  # normalised 0–1 value of each signal
    reasons: list[Reason] = field(default_factory=list)


def min_max(values: np.ndarray) -> np.ndarray:
    if values.size == 0:
        return values.astype(np.float64)
    lo, hi = float(values.min()), float(values.max())
    if hi - lo < 1e-9:
        return np.zeros_like(values, dtype=np.float64)
    return (values - lo) / (hi - lo)


def level_compatibility(user_level: str | None, book_level: str | None) -> float:
    """1 same level, 0.6 one step up (a stretch), 0.4 one step down, 0 two apart, 0.5 when unknown."""
    if user_level not in LEVELS or book_level not in LEVELS:
        return 0.5
    diff = LEVELS.index(book_level) - LEVELS.index(user_level)
    return {0: 1.0, 1: 0.6, -1: 0.4}.get(diff, 0.0)


class HybridRecommender:
    def __init__(self, books: Sequence[Book], content: ContentIndex, coread: CoReadIndex | None = None,
                 weights: Weights | None = None, settings: Settings | None = None,
                 genre_names: Mapping[str, str] | None = None):
        if content.ids != [b.id for b in books]:
            raise ValueError("content index must be built from the same books, in the same order")
        if coread is not None and coread.ids != content.ids:
            raise ValueError("co-read index must use the same book order as the content index")
        self.books = list(books)
        self.content = content
        self.coread = coread
        self.weights = weights or Weights()
        self.settings = settings or Settings()
        self.genre_names = dict(genre_names or {})
        self.n = len(self.books)

        self.genre_keys = sorted({g for b in books for g in b.genres})
        self.author_keys = sorted({a.key for b in books for a in b.authors})
        g_pos = {g: i for i, g in enumerate(self.genre_keys)}
        a_pos = {a: i for i, a in enumerate(self.author_keys)}
        self.G = np.zeros((self.n, len(self.genre_keys)))
        self.A = np.zeros((self.n, len(self.author_keys)))
        for i, b in enumerate(books):
            for g in b.genres:
                self.G[i, g_pos[g]] = 1.0
            for a in b.authors:
                self.A[i, a_pos[a.key]] = 1.0
        self.author_names = {a.key: a.name for b in books for a in b.authors}
        self.popularity = np.array([b.popularity for b in books])
        self.levels = [b.level for b in books]
        self.level_conf = np.array([b.level_confidence for b in books])
        self.bands = [length_band(b.page_count) for b in books]

    # ------------------------------------------------------------------------------------------ public API

    def with_settings(self, **changes) -> "HybridRecommender":
        """A copy sharing the (read-only) matrices but with its own settings — safe per request."""
        scoped = copy.copy(self)
        scoped.settings = replace(self.settings, **changes)
        return scoped

    def recommend(self, user: UserProfile, n: int = 20, exclude: Iterable[BookId] = ()) -> list[Recommendation]:
        candidates = self._candidates(user, exclude)
        if not candidates.any():
            return []
        parts = self._signals(user, candidates)
        score = sum(getattr(self.weights, s) * parts[s] for s in SIGNALS)
        score = score + self.settings.popularity_tiebreak * self.popularity
        score = np.where(candidates, score, -np.inf)

        top = self.diversify(np.argsort(-score, kind="stable")[: int(candidates.sum())], n)
        return [self._recommendation(i, float(score[i]), parts, user) for i in top]

    def diversify(self, ranked: Sequence[int], n: int) -> list[int]:
        """Walk the ranking, skipping books whose first author already has `max_per_author` slots."""
        cap = self.settings.max_per_author
        if not cap:
            return list(ranked[:n])
        taken: dict[str, int] = {}
        out: list[int] = []
        for i in ranked:
            authors = self.books[i].authors
            key = authors[0].key if authors else None
            if key is not None and taken.get(key, 0) >= cap:
                continue
            if key is not None:
                taken[key] = taken.get(key, 0) + 1
            out.append(int(i))
            if len(out) == n:
                break
        return out

    def explain(self, user: UserProfile, book_id: BookId) -> Recommendation | None:
        """Signals and reasons for one book, scored against the same candidate set as the feed."""
        i = self.content.position.get(book_id)
        if i is None:
            return None
        candidates = self._candidates(user, ())
        candidates[i] = True  # explain it even if it is on the user's shelves
        parts = self._signals(user, candidates)
        score = sum(getattr(self.weights, s) * parts[s][i] for s in SIGNALS) + self.settings.popularity_tiebreak * self.popularity[i]
        return self._recommendation(i, float(score), parts, user)

    def rank(self, user: UserProfile, n: int = 10, exclude: Iterable[BookId] = ()) -> list[BookId]:
        return [r.book_id for r in self.recommend(user, n, exclude)]

    def components(self, user: UserProfile, exclude: Iterable[BookId] = ()) -> tuple[np.ndarray, np.ndarray]:
        """(candidate mask, n×4 matrix of normalised signals in SIGNALS order) — lets evaluation re-weight cheaply."""
        candidates = self._candidates(user, exclude)
        parts = self._signals(user, candidates)
        return candidates, np.column_stack([parts[s] for s in SIGNALS])

    def similar(self, book_id: BookId, n: int = 10, exclude: Iterable[BookId] = (),
                other_authors_only: bool = True) -> list[Recommendation]:
        """
        Books like this one: content similarity, blended with co-reading when readers exist for it.
        By default the book's own authors are left out — the book page already lists "More by <author>",
        and an author's other books would otherwise fill every slot.
        """
        i = self.content.position[book_id]
        content = self.content.similarity[i].astype(np.float64)
        parts = {"content": min_max(content)}
        if self.coread is not None and self.coread.similarity[i].any():
            parts["history"] = min_max(self.coread.similarity[i].astype(np.float64))
            score = 0.6 * parts["content"] + 0.4 * parts["history"]
        else:
            score = parts["content"]
        mask = np.ones(self.n, dtype=bool)
        mask[i] = False
        mask[self.content.positions(exclude)] = False
        if other_authors_only:
            own = {a.key for a in self.books[i].authors}
            mask &= np.array([not own & {a.key for a in b.authors} for b in self.books])
        score = np.where(mask, score, -np.inf)
        title = self.books[i].title
        out = []
        for j in self.diversify(np.argsort(-score, kind="stable")[: int(mask.sum())], n):
            reasons = []
            if parts.get("history") is not None and parts["history"][j] >= 0.3:
                reasons.append(Reason("history", f"Readers who loved {title} also loved this.", 0.4 * parts["history"][j], book_id))
            shared = [self._genre_name(g) for g in self.books[j].genres if g in self.books[i].genres]
            if shared:
                reasons.append(Reason("content", f"Shares {_join(shared)} with {title}.", 0.6 * parts["content"][j], book_id))
            elif parts["content"][j] >= 0.3:
                reasons.append(Reason("content", f"Similar themes to {title}.", 0.6 * parts["content"][j], book_id))
            reasons.sort(key=lambda r: -r.contribution)
            out.append(Recommendation(self.books[j].id, float(score[j]),
                                      {k: float(v[j]) for k, v in parts.items()}, reasons))
        return out

    # ------------------------------------------------------------------------------------------ signals

    def _user_weights(self, user: UserProfile) -> np.ndarray:
        w = np.zeros(self.n)
        for it in user.interactions:  # later entries win, matching "the latest status counts"
            if it.book_id in self.content.position:
                w[self.content.position[it.book_id]] = interaction_weight(it)
        return w

    def _candidates(self, user: UserProfile, exclude: Iterable[BookId]) -> np.ndarray:
        s = self.settings
        mask = np.ones(self.n, dtype=bool)
        for it in user.interactions:
            pos = self.content.position.get(it.book_id)
            if pos is None:
                continue
            if (it.status == "READ" and s.exclude_read) or (it.status == "DROPPED" and s.exclude_dropped) \
                    or (it.status in ("WANT_TO_READ", "CURRENTLY_READING") and s.exclude_shelved):
                mask[pos] = False
        mask[self.content.positions(exclude)] = False
        if s.strict_level and user.reading_level in LEVELS:
            for i, lvl in enumerate(self.levels):
                if lvl and self.level_conf[i] >= s.strict_level_min_confidence \
                        and level_compatibility(user.reading_level, lvl) < 0.6:
                    mask[i] = False
        return mask

    def _signals(self, user: UserProfile, candidates: np.ndarray) -> dict[str, np.ndarray]:
        s = self.settings
        w = self._user_weights(user)
        pos_idx, neg_idx = np.flatnonzero(w > 0), np.flatnonzero(w < 0)
        evidence: dict[str, np.ndarray] = {}

        def normalised(raw: np.ndarray) -> np.ndarray:
            out = np.zeros(self.n)
            out[candidates] = min_max(raw[candidates])
            return out

        # content ------------------------------------------------------------------------------------
        raw_content = np.zeros(self.n)
        if len(pos_idx):
            sims = self.content.similarity[pos_idx].astype(np.float64) * w[pos_idx, None]
            k = min(s.content_top_k, len(pos_idx))
            raw_content = -np.partition(-sims, k - 1, axis=0)[:k].mean(axis=0)
            evidence["content"] = pos_idx[sims.argmax(axis=0)]
        if len(neg_idx):
            raw_content -= s.dislike_penalty * (self.content.similarity[neg_idx] * -w[neg_idx, None]).max(axis=0)
        content = normalised(raw_content)

        # history ------------------------------------------------------------------------------------
        cf = np.zeros(self.n)
        if self.coread is not None and w.any():
            cf = w @ self.coread.similarity
            if len(pos_idx):
                evidence["coread"] = pos_idx[(self.coread.similarity[pos_idx] * w[pos_idx, None]).argmax(axis=0)]
        total = np.abs(w).sum() or 1.0
        genre_interest = (w @ self.G) / total
        author_interest = (w @ self.A) / total
        genre_affinity = (self.G @ genre_interest) / np.maximum(self.G.sum(axis=1), 1.0)
        affinity = 0.6 * genre_affinity + 0.4 * (self.A @ author_interest)
        cf_n, aff_n = normalised(cf), normalised(affinity)
        history = s.history_mix[0] * cf_n + s.history_mix[1] * aff_n

        # preference ---------------------------------------------------------------------------------
        mix = dict(zip(("genres", "authors", "length"), s.preference_mix))
        active = {k: v for k, v in mix.items() if
                  (k == "genres" and user.favourite_genres) or (k == "authors" and user.favourite_authors)
                  or (k == "length" and user.preferred_length)}
        preference = np.zeros(self.n)
        if active:
            norm = sum(active.values())
            if "genres" in active:
                fav = np.array([g in user.favourite_genres for g in self.genre_keys], dtype=float)
                preference += active["genres"] / norm * (self.G @ fav) / np.maximum(self.G.sum(axis=1), 1.0)
            if "authors" in active:
                fav = np.array([a in user.favourite_authors for a in self.author_keys], dtype=float)
                preference += active["authors"] / norm * np.minimum(self.A @ fav, 1.0)
            if "length" in active:
                preference += active["length"] / norm * np.array([b == user.preferred_length for b in self.bands])

        # level --------------------------------------------------------------------------------------
        compat = np.array([level_compatibility(user.reading_level, lvl) for lvl in self.levels])
        level = self.level_conf * compat + (1 - self.level_conf) * 0.5

        return {"content": content, "preference": preference, "history": history, "level": level,
                "_cf": cf_n, "_affinity": aff_n, "_genre_interest": genre_interest, "_evidence": evidence}

    # ------------------------------------------------------------------------------------------ explanations

    def _recommendation(self, i: int, score: float, parts: dict, user: UserProfile) -> Recommendation:
        W, s = self.weights, self.settings
        book = self.books[i]
        ev = parts["_evidence"]
        reasons: list[Reason] = []

        def title_at(pos: int) -> str:
            return self.books[pos].title

        c = W.content * parts["content"][i]
        if c >= 0.08 and "content" in ev:
            reasons.append(Reason("content", f"Recommended because you enjoyed {title_at(ev['content'][i])}.",
                                  c, self.books[ev["content"][i]].id))

        cf = W.history * s.history_mix[0] * parts["_cf"][i]
        if cf >= 0.06 and "coread" in ev:
            reasons.append(Reason("history", f"Readers who loved {title_at(ev['coread'][i])} also loved this.",
                                  cf, self.books[ev["coread"][i]].id))

        aff = W.history * s.history_mix[1] * parts["_affinity"][i]
        if aff >= 0.06 and book.genres:
            interest = parts["_genre_interest"]
            best = max(book.genres, key=lambda g: interest[self.genre_keys.index(g)])
            if interest[self.genre_keys.index(best)] > 0.1:
                reasons.append(Reason("history", f"You frequently read {self._genre_name(best).lower()} books.", aff))

        p = W.preference * parts["preference"][i]
        fav_authors = [a.name for a in book.authors if a.key in user.favourite_authors]
        if fav_authors:
            reasons.append(Reason("preference", f"{fav_authors[0]} is one of your favourite authors.", p + 0.01))
        fav_genres = [self._genre_name(g) for g in book.genres if g in user.favourite_genres]
        if fav_genres and p >= 0.05:
            reasons.append(Reason("preference", f"Matches your favourite {_plural('genre', len(fav_genres))}: "
                                                f"{_join(fav_genres)}.", p))

        if user.reading_level in LEVELS and book.level in LEVELS and self.level_conf[i] >= 0.5:
            compat = level_compatibility(user.reading_level, book.level)
            lvl = user.reading_level.lower()
            if compat == 1.0:
                reasons.append(Reason("level", f"Written at your {lvl} reading level.", W.level * parts["level"][i]))
            elif compat == 0.6:
                reasons.append(Reason("level", f"A great next step up from your {lvl} reading level.",
                                      W.level * parts["level"][i]))

        if not reasons:
            reasons.append(Reason("popularity", "Popular with readers right now.", s.popularity_tiebreak * self.popularity[i]))
        reasons.sort(key=lambda r: -r.contribution)
        signals = {sig: round(float(parts[sig][i]), 4) for sig in SIGNALS}
        return Recommendation(book.id, score, signals, reasons[:3])

    def _genre_name(self, slug: str) -> str:
        return self.genre_names.get(slug) or slug.replace("-", " ").title()


# ---------------------------------------------------------------------------------------------- baselines


class PopularityRecommender:
    """Most-read books first. The baseline every personalised method must beat."""

    def __init__(self, book_ids: Sequence[BookId], counts: Mapping[BookId, float]):
        self.order = sorted(book_ids, key=lambda b: -counts.get(b, 0.0))

    def explain(self, user: UserProfile, book_id: BookId) -> Recommendation | None:
        """Signals and reasons for one book, scored against the same candidate set as the feed."""
        i = self.content.position.get(book_id)
        if i is None:
            return None
        candidates = self._candidates(user, ())
        candidates[i] = True  # explain it even if it is on the user's shelves
        parts = self._signals(user, candidates)
        score = sum(getattr(self.weights, s) * parts[s][i] for s in SIGNALS) + self.settings.popularity_tiebreak * self.popularity[i]
        return self._recommendation(i, float(score), parts, user)

    def rank(self, user: UserProfile, n: int = 10, exclude: Iterable[BookId] = ()) -> list[BookId]:
        seen = set(exclude) | {i.book_id for i in user.interactions}
        return [b for b in self.order if b not in seen][:n]


class GenreRecommender:
    """Books from the genres the user rates highly (plus explicit favourites), most popular first."""

    def __init__(self, books: Sequence[Book], counts: Mapping[BookId, float]):
        self.books = list(books)
        self.genres = {b.id: b.genres for b in books}
        top = max(counts.values(), default=1.0) or 1.0
        self.popularity = {b.id: counts.get(b.id, 0.0) / top for b in books}

    def explain(self, user: UserProfile, book_id: BookId) -> Recommendation | None:
        """Signals and reasons for one book, scored against the same candidate set as the feed."""
        i = self.content.position.get(book_id)
        if i is None:
            return None
        candidates = self._candidates(user, ())
        candidates[i] = True  # explain it even if it is on the user's shelves
        parts = self._signals(user, candidates)
        score = sum(getattr(self.weights, s) * parts[s][i] for s in SIGNALS) + self.settings.popularity_tiebreak * self.popularity[i]
        return self._recommendation(i, float(score), parts, user)

    def rank(self, user: UserProfile, n: int = 10, exclude: Iterable[BookId] = ()) -> list[BookId]:
        share: dict[str, float] = {g: 1.0 for g in user.favourite_genres}
        for it in user.interactions:
            wt = interaction_weight(it)
            for g in self.genres.get(it.book_id, ()):
                share[g] = share.get(g, 0.0) + wt
        seen = set(exclude) | {i.book_id for i in user.interactions}

        def score(b: Book) -> float:
            g = max((share.get(x, 0.0) for x in b.genres), default=0.0)
            return g + 0.001 * self.popularity[b.id]  # popularity only breaks ties

        return [b.id for b in sorted((b for b in self.books if b.id not in seen), key=lambda b: -score(b))][:n]


def _join(items: list[str]) -> str:
    return items[0] if len(items) == 1 else ", ".join(items[:-1]) + " and " + items[-1]


def _plural(word: str, n: int) -> str:
    return word if n == 1 else word + "s"

"""Plain data types shared by the similarity, recommender and classifier modules (no I/O here)."""
from __future__ import annotations

from dataclasses import dataclass, field
from typing import Hashable

BookId = Hashable  # DB id in production, Open Library work id in offline evaluation

LEVELS = ("BEGINNER", "MEDIUM", "ADVANCED")
STATUSES = ("WANT_TO_READ", "CURRENTLY_READING", "READ", "DROPPED")


@dataclass(frozen=True)
class Author:
    key: str  # normalised name, e.g. 'jrr tolkien' — stable across data sources
    name: str  # display name


@dataclass(frozen=True)
class Book:
    id: BookId
    title: str
    description: str = ""
    genres: tuple[str, ...] = ()  # genre slugs
    authors: tuple[Author, ...] = ()
    page_count: int | None = None
    popularity: float = 0.0  # 0..1
    level: str | None = None  # effective reading level, if classified
    level_confidence: float = 0.0


@dataclass(frozen=True)
class Interaction:
    book_id: BookId
    status: str  # one of STATUSES
    rating: int | None = None  # 1..5, only for READ


@dataclass
class UserProfile:
    reading_level: str | None = None
    favourite_genres: frozenset[str] = frozenset()
    favourite_authors: frozenset[str] = frozenset()  # author keys
    preferred_length: str | None = None  # SHORT | MEDIUM | LONG
    interactions: list[Interaction] = field(default_factory=list)


# How strongly each library entry says "more like this" (+) or "less like this" (−).
RATING_WEIGHTS = {5: 1.0, 4: 0.75, 3: 0.25, 2: -0.5, 1: -1.0}
STATUS_WEIGHTS = {"READ": 0.6, "CURRENTLY_READING": 0.6, "WANT_TO_READ": 0.3, "DROPPED": -0.8}


def interaction_weight(i: Interaction) -> float:
    if i.status == "READ" and i.rating is not None:
        return RATING_WEIGHTS.get(i.rating, 0.0)
    return STATUS_WEIGHTS.get(i.status, 0.0)


# Page-count bands; must match BookSearchCriteria.pageRange in the backend.
def length_band(pages: int | None) -> str | None:
    if not pages:
        return None
    if pages < 250:
        return "SHORT"
    return "MEDIUM" if pages <= 450 else "LONG"

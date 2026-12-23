"""Load the catalogue as domain Books — from the seed JSON (offline evaluation) or from MySQL (the running service)."""
from __future__ import annotations

import json
from pathlib import Path

from app.domain import Author, Book

GENRE_NAMES = {
    "fantasy": "Fantasy", "romance": "Romance", "mystery": "Mystery", "thriller": "Thriller",
    "science-fiction": "Science Fiction", "historical-fiction": "Historical Fiction", "horror": "Horror",
    "self-help": "Self-help", "philosophy": "Philosophy", "classics": "Classics", "young-adult": "Young Adult",
    "biography": "Biography", "adventure": "Adventure", "other": "Other",
}


def books_from_seed(path: Path) -> list[Book]:
    """Books keyed by Open Library work id (the id the evaluation data is mapped to)."""
    records = json.loads(Path(path).read_text(encoding="utf-8"))
    return [
        Book(
            id=r["olWorkId"],
            title=r["title"],
            description=r.get("description") or "",
            genres=tuple(r.get("genres") or ()),
            authors=tuple(Author(a["normalized"], a["name"]) for a in r.get("authors") or ()),
            page_count=r.get("pageCount"),
            popularity=float(r.get("popularityScore") or 0.0),
        )
        for r in records
    ]


def books_from_mysql(settings) -> tuple[list[Book], dict]:
    """
    Books keyed by database id, plus {db id: Open Library work id} for joining offline artifacts.
    Read-only: three SELECTs, assembled in Python (about a second for a few thousand books).
    """
    import mysql.connector  # imported lazily so tests and offline scripts do not need a database driver

    conn = mysql.connector.connect(host=settings.db_host, port=settings.db_port, database=settings.db_name,
                                   user=settings.db_username, password=settings.db_password)
    try:
        cur = conn.cursor(dictionary=True)
        cur.execute("""SELECT id, title, description, page_count, popularity_score, open_library_work_id,
                              reading_level, reading_level_confidence FROM books ORDER BY id""")
        rows = cur.fetchall()
        cur.execute("""SELECT ba.book_id, a.normalized_name, a.name FROM book_authors ba
                       JOIN authors a ON a.id = ba.author_id ORDER BY ba.book_id, ba.author_order""")
        authors: dict[int, list[Author]] = {}
        for r in cur.fetchall():
            authors.setdefault(r["book_id"], []).append(Author(r["normalized_name"], r["name"]))
        cur.execute("SELECT bg.book_id, g.slug FROM book_genres bg JOIN genres g ON g.id = bg.genre_id")
        genres: dict[int, list[str]] = {}
        for r in cur.fetchall():
            genres.setdefault(r["book_id"], []).append(r["slug"])
    finally:
        conn.close()

    books = [
        Book(
            id=r["id"], title=r["title"], description=r["description"] or "",
            genres=tuple(sorted(genres.get(r["id"], ()))), authors=tuple(authors.get(r["id"], ())),
            page_count=r["page_count"], popularity=float(r["popularity_score"] or 0.0),
            level=r["reading_level"], level_confidence=float(r["reading_level_confidence"] or 0.0),
        )
        for r in rows
    ]
    return books, {r["id"]: r["open_library_work_id"] for r in rows if r["open_library_work_id"]}

"""
Load database/seed/catalogue.json into MySQL. Safe to re-run: books are matched by Open Library work id,
authors by Open Library key or normalised name, so a second run updates rows instead of duplicating them.

    python ingestion/load_catalogue.py                 # reads DB settings from backend/.env
    python ingestion/load_catalogue.py --dry-run       # validate the file only

Run the backend once first so Flyway has created the schema.
Reading levels are not touched here (they come from the classifier in phase 3, or from an admin).
"""
from __future__ import annotations

import argparse
import json
import os
import re
import sys
from urllib.parse import urlparse

from common import ROOT, load_env

SEED = ROOT / "database" / "seed" / "catalogue.json"


def db_settings() -> dict:
    """Reuse the backend's DB_URL / DB_USERNAME / DB_PASSWORD so there is one source of truth."""
    load_env(ROOT / "backend" / ".env", ROOT / ".env")
    url = os.environ.get("DB_URL", "jdbc:mysql://localhost:3306/purr_prose")
    parsed = urlparse(url.removeprefix("jdbc:"))
    password = os.environ.get("DB_PASSWORD")
    if not password:
        sys.exit("DB_PASSWORD is not set (put it in backend/.env).")
    return {
        "host": parsed.hostname or "localhost",
        "port": parsed.port or 3306,
        "database": parsed.path.lstrip("/") or "purr_prose",
        "user": os.environ.get("DB_USERNAME", "purr"),
        "password": password,
    }


def validate(records: list[dict]) -> list[str]:
    problems = []
    seen = set()
    for i, r in enumerate(records):
        where = f"record {i} ({r.get('title')!r})"
        if not r.get("olWorkId") or r["olWorkId"] in seen:
            problems.append(f"{where}: missing or duplicate olWorkId")
        seen.add(r.get("olWorkId"))
        if not r.get("title") or not r.get("authors") or not r.get("genres"):
            problems.append(f"{where}: needs title, authors and genres")
        if r.get("isbn13") and not re.fullmatch(r"\d{13}", r["isbn13"]):
            problems.append(f"{where}: bad isbn13")
        if r.get("averageRating") is not None and not 0 <= r["averageRating"] <= 5:
            problems.append(f"{where}: rating out of range")
    return problems


def upsert_author(cur, a: dict) -> int:
    if a.get("olKey"):
        cur.execute("SELECT id FROM authors WHERE open_library_key = %s", (a["olKey"],))
        row = cur.fetchone()
        if row:
            return row[0]
    cur.execute("SELECT id, open_library_key FROM authors WHERE normalized_name = %s", (a["normalized"],))
    row = cur.fetchone()
    if row:
        if a.get("olKey") and not row[1]:
            cur.execute("UPDATE authors SET open_library_key = %s WHERE id = %s", (a["olKey"], row[0]))
        return row[0]
    cur.execute("INSERT INTO authors (name, normalized_name, open_library_key) VALUES (%s, %s, %s)",
                (a["name"], a["normalized"], a.get("olKey")))
    return cur.lastrowid


BOOK_COLUMNS = ["title", "subtitle", "normalized_title", "description", "description_source", "isbn10", "isbn13",
                "publication_year", "publisher", "page_count", "language_code", "cover_url", "average_rating",
                "ratings_count", "popularity_score", "google_books_id"]


def book_values(r: dict) -> list:
    return [r["title"][:500], (r.get("subtitle") or None) and r["subtitle"][:500], r["normalizedTitle"][:500],
            r["description"], r.get("descriptionSource"), r.get("isbn10"), r.get("isbn13"), r.get("publicationYear"),
            r.get("publisher"), r.get("pageCount"), r.get("languageCode"), r.get("coverUrl"), r.get("averageRating"),
            r.get("ratingsCount") or 0, r.get("popularityScore") or 0, r.get("googleBooksId")]


def upsert_book(cur, r: dict, errors) -> tuple[int, bool]:
    cur.execute("SELECT id FROM books WHERE open_library_work_id = %s", (r["olWorkId"],))
    row = cur.fetchone()
    values = book_values(r)
    try:
        if row:
            sets = ", ".join(f"{c} = %s" for c in BOOK_COLUMNS)
            cur.execute(f"UPDATE books SET {sets} WHERE id = %s", values + [row[0]])
            return row[0], False
        cols = ", ".join(BOOK_COLUMNS + ["open_library_work_id"])
        cur.execute(f"INSERT INTO books ({cols}) VALUES ({', '.join(['%s'] * (len(BOOK_COLUMNS) + 1))})",
                    values + [r["olWorkId"]])
        return cur.lastrowid, True
    except errors.IntegrityError as e:
        # An ISBN / Google id already belongs to another row (editions shared between works): drop identifiers and retry.
        if r.get("isbn13") or r.get("isbn10") or r.get("googleBooksId"):
            print(f"  ! {r['title']}: {e.msg}; storing without conflicting identifiers", file=sys.stderr)
            return upsert_book(cur, {**r, "isbn10": None, "isbn13": None, "googleBooksId": None}, errors)
        raise


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--file", default=str(SEED))
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()

    records = json.loads(open(args.file, encoding="utf-8").read())
    problems = validate(records)
    if problems:
        print("\n".join(problems[:20]), file=sys.stderr)
        sys.exit(f"{len(problems)} problems in {args.file}")
    print(f"{len(records)} records look valid.")
    if args.dry_run:
        return

    import mysql.connector
    from mysql.connector import errors

    conn = mysql.connector.connect(**db_settings())
    cur = conn.cursor()
    cur.execute("SELECT slug, id FROM genres")
    genre_ids = dict(cur.fetchall())
    missing = {g for r in records for g in r["genres"]} - genre_ids.keys()
    if missing:
        sys.exit(f"Unknown genre slugs {missing}: has the backend run its migrations?")

    inserted = updated = 0
    try:
        for i, r in enumerate(records, 1):
            book_id, is_new = upsert_book(cur, r, errors)
            inserted += is_new
            updated += not is_new
            author_ids = list(dict.fromkeys(upsert_author(cur, a) for a in r["authors"]))
            cur.execute("DELETE FROM book_authors WHERE book_id = %s", (book_id,))
            cur.executemany("INSERT INTO book_authors (book_id, author_id, author_order) VALUES (%s, %s, %s)",
                            [(book_id, aid, order) for order, aid in enumerate(author_ids)])
            cur.execute("DELETE FROM book_genres WHERE book_id = %s", (book_id,))
            cur.executemany("INSERT INTO book_genres (book_id, genre_id) VALUES (%s, %s)",
                            [(book_id, genre_ids[g]) for g in dict.fromkeys(r["genres"])])
            if i % 100 == 0:
                print(f"  {i}/{len(records)}")
        conn.commit()
    except Exception:
        conn.rollback()
        raise
    finally:
        cur.close()
        conn.close()
    print(f"Done: {inserted} inserted, {updated} updated.")


if __name__ == "__main__":
    main()

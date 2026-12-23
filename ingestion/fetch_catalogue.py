"""
Build the Purr & Prose seed catalogue from Open Library, using Google Books only to fill gaps.

    python ingestion/fetch_catalogue.py --per-genre 60

Output: database/seed/catalogue.json (one record per work, de-duplicated).

Sources and why:
  * Open Library search  -> candidates, authors, ISBNs, page counts, ratings, reading-log popularity (CC0 data)
  * Open Library works   -> description (preferred: CC0)
  * Google Books         -> fallback description / page count / publisher, only when Open Library lacks them
All HTTP responses are cached in ingestion/cache/, so re-runs are free and don't spend API quota.
"""
from __future__ import annotations

import argparse
import json
import math
import os
import re
import sys
from collections import Counter
from pathlib import Path

from common import (ROOT, CachedHttp, QuotaExceeded, clean_description, display_author, load_env,
                    normalize_author, normalize_title, pick_isbns)
from genres import GENRE_QUERIES, genres_for

OL_SEARCH = "https://openlibrary.org/search.json"
GOOGLE = "https://www.googleapis.com/books/v1/volumes"
SEARCH_FIELDS = ",".join([
    "key", "title", "subtitle", "author_name", "author_key", "first_publish_year", "isbn",
    "number_of_pages_median", "ratings_average", "ratings_count", "readinglog_count", "cover_i",
    "subject", "publisher", "language", "editions", "editions.title", "editions.language",
])
MIN_DESCRIPTION_CHARS = 120
MIN_RATINGS_FOR_AVERAGE = 5
OUTPUT = ROOT / "database" / "seed" / "catalogue.json"


def log(*args):
    print(*args, file=sys.stderr, flush=True)


# Omnibus / collected editions duplicate individual books and distort similarity, so they are skipped.
OMNIBUS = re.compile(r"\b(complete (collection|works|novels|stories)|box(ed)? set|collection|omnibus|trilogy set)\b"
                     r"|\[\d+ (novels|plays|stories)|^(novels|works)\b", re.I)
# Function words that mark a non-English original title ("Die Verwandlung", "Le petit prince").
FOREIGN_WORDS = {"der", "die", "das", "und", "zum", "zur", "ein", "eine", "le", "la", "les", "un", "une", "des", "du",
                 "el", "los", "las", "il", "lo", "gli", "och", "och", "het", "een", "y"}
MESSY_EDITION = re.compile(r"notes|commentary|study|guide|summary|edition|classics\)|\(|\[|:", re.I)


def english_title(doc: dict) -> str | None:
    """The English title for a work, or None if we cannot find a clean one.

    Open Library titles a work in its original language. With lang=en the search returns an English edition, but
    edition titles are messy ("Macbeth (The Academy Classics)"), so they are used only when the original looks foreign.
    """
    title = doc["title"].strip()
    words = set(re.findall(r"[a-z]+", title.lower()))
    non_latin = bool(re.search(r"[^\x00-\u024F\s\d\W]", title))
    looks_foreign = non_latin or bool(words & FOREIGN_WORDS)
    if not looks_foreign:
        return title
    edition = ((doc.get("editions") or {}).get("docs") or [{}])[0]
    candidate = (edition.get("title") or "").strip()
    if "eng" in (edition.get("language") or []) and candidate and not MESSY_EDITION.search(candidate):
        return candidate
    return None


# Hand-checked English titles for works whose Open Library "English" edition still carries a foreign title.
# Keep this list short and reviewed; titles that are genuinely used in English (Les Misérables) stay as they are.
TITLE_OVERRIDES = {
    "El Principito / The Little Prince": "The Little Prince",
    "Le Comte de Monte-Cristo": "The Count of Monte Cristo",
    "La comedia di Dante Alighieri": "The Divine Comedy",
    "Die leiden des jungen Werthers": "The Sorrows of Young Werther",
}

SMALL_WORDS = {"a", "an", "and", "as", "at", "but", "by", "for", "in", "nor", "of", "on", "or", "the", "to", "with"}


def fix_case(text: str) -> str:
    """Title-case text that arrived entirely in lower case ('the words i wish i said')."""
    if text != text.lower():
        return text
    words = text.split()
    return " ".join(w if (i and w in SMALL_WORDS) else w[:1].upper() + w[1:] for i, w in enumerate(words))


def collect_candidates(ol: CachedHttp, per_genre: int) -> dict[str, dict]:
    """Return work_key -> search doc, with the genres it was collected for."""
    works: dict[str, dict] = {}
    for slug, queries in GENRE_QUERIES.items():
        taken = 0
        for query in queries:
            if taken >= per_genre:
                break
            # Over-fetch: some candidates will be dropped for missing descriptions or duplicates.
            data = ol.get_json(OL_SEARCH, {
                "q": f"{query} language:eng", "sort": "readinglog", "limit": int(per_genre * 1.8), "lang": "en",
                "fields": SEARCH_FIELDS,
            }) or {}
            for doc in data.get("docs", []):
                if taken >= per_genre * 1.5:
                    break
                if not doc.get("title") or not doc.get("author_name") or not doc.get("first_publish_year"):
                    continue
                if doc.get("language") and "eng" not in doc["language"]:
                    continue
                if OMNIBUS.search(doc["title"]):
                    continue
                english = english_title(doc)
                if not english:
                    continue
                doc["title"] = TITLE_OVERRIDES.get(english, english)
                key = doc["key"].split("/")[-1]
                if key in works:
                    if slug not in works[key]["_genres"]:
                        works[key]["_genres"].append(slug)
                    continue
                doc["_genres"] = [slug]
                works[key] = doc
                taken += 1
        log(f"  {slug:<20} candidates so far: {len(works)}")
    return works


def google_lookup(google: CachedHttp | None, title: str, author: str) -> dict | None:
    if google is None:
        return None
    q = f'intitle:"{title}" inauthor:"{author.split()[-1]}"'
    data = google.get_json(GOOGLE, {
        "q": q, "maxResults": 3, "printType": "books", "langRestrict": "en", "key": os.environ.get("GOOGLE_BOOKS_API_KEY", ""),
    }) or {}
    want = normalize_title(title)
    for item in data.get("items", []):
        info = item.get("volumeInfo", {})
        if normalize_title(info.get("title", "")).startswith(want[:25]):
            return {"id": item.get("id"), **info}
    return None


def build_record(key: str, doc: dict, ol: CachedHttp, google: CachedHttp | None) -> dict | None:
    work = ol.get_json(f"https://openlibrary.org/works/{key}.json", {}) or {}
    description = clean_description(work.get("description"))
    description_source = "OPEN_LIBRARY" if description else None
    page_count = doc.get("number_of_pages_median")
    publisher = None
    google_id = None
    g_rating = None

    needs_google = (not description or len(description) < MIN_DESCRIPTION_CHARS) or not page_count
    if needs_google:
        g = google_lookup(google, doc["title"], doc["author_name"][0])
        if g:
            google_id = g.get("id")
            g_desc = clean_description(g.get("description"))
            if g_desc and len(g_desc) >= MIN_DESCRIPTION_CHARS and (not description or len(description) < MIN_DESCRIPTION_CHARS):
                description, description_source = g_desc, "GOOGLE_BOOKS"
            page_count = page_count or g.get("pageCount") or None
            publisher = g.get("publisher")
            if (g.get("ratingsCount") or 0) >= MIN_RATINGS_FOR_AVERAGE:
                g_rating = (float(g["averageRating"]), int(g["ratingsCount"]))

    if not description or len(description) < MIN_DESCRIPTION_CHARS:
        return None  # a book without a real description cannot be matched by content similarity

    if not publisher:
        publisher = next((p for p in doc.get("publisher", []) if re.fullmatch(r"[\x20-\x7E]+", p)), None)

    if (doc.get("ratings_count") or 0) >= MIN_RATINGS_FOR_AVERAGE:
        rating, rating_count = round(float(doc["ratings_average"]), 2), int(doc["ratings_count"])
    elif g_rating:
        rating, rating_count = g_rating
    else:
        rating, rating_count = None, int(doc.get("ratings_count") or 0)

    isbn10, isbn13 = pick_isbns(doc.get("isbn", []))
    authors = []
    for i, name in enumerate(doc["author_name"][:4]):
        ol_key = doc.get("author_key", [None] * 4)[i] if i < len(doc.get("author_key", [])) else None
        authors.append({"name": fix_case(display_author(name)), "normalized": normalize_author(name), "olKey": ol_key})

    subjects = list(dict.fromkeys((doc.get("subject") or []) + (work.get("subjects") or [])))
    return {
        "olWorkId": key,
        "title": fix_case(doc["title"].strip()),
        "subtitle": (doc.get("subtitle") or "").strip() or None,
        "normalizedTitle": normalize_title(doc["title"]),
        "description": description[:6000],
        "descriptionSource": description_source,
        "isbn10": isbn10,
        "isbn13": isbn13,
        "publicationYear": doc.get("first_publish_year"),
        "publisher": publisher[:255] if publisher else None,
        "pageCount": int(page_count) if page_count and int(page_count) > 0 else None,
        "languageCode": "en",
        "coverUrl": f"https://covers.openlibrary.org/b/id/{doc['cover_i']}-L.jpg" if doc.get("cover_i") else None,
        "averageRating": rating,
        "ratingsCount": rating_count,
        "readinglogCount": int(doc.get("readinglog_count") or 0),
        "googleBooksId": google_id,
        "authors": authors,
        "genres": genres_for(doc["_genres"], subjects),
        "subjects": subjects[:20],
    }


def deduplicate(records: list[dict]) -> list[dict]:
    """Same normalised title + first author = same book (OL sometimes splits a work). Keep the most read."""
    records.sort(key=lambda r: r["readinglogCount"], reverse=True)
    seen, seen_isbn, out = set(), set(), []
    for r in records:
        k = (r["normalizedTitle"], r["authors"][0]["normalized"])
        if k in seen:
            continue
        seen.add(k)
        for field in ("isbn10", "isbn13"):  # ISBNs are UNIQUE in the schema
            if r[field] in seen_isbn:
                r[field] = None
            elif r[field]:
                seen_isbn.add(r[field])
        out.append(r)
    return out


def add_popularity(records: list[dict]) -> None:
    """Popularity in [0,1]: log-scaled Open Library reading-log count (want-to-read + reading + read)."""
    top = max((r["readinglogCount"] for r in records), default=0)
    for r in records:
        r["popularityScore"] = round(math.log1p(r["readinglogCount"]) / math.log1p(top), 4) if top else 0.0


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--per-genre", type=int, default=60, help="target books per genre before de-duplication")
    parser.add_argument("--no-google", action="store_true", help="use Open Library only")
    args = parser.parse_args()

    load_env(ROOT / ".env", ROOT / "ingestion" / ".env")
    ua = os.environ.get("OPEN_LIBRARY_USER_AGENT", "PurrAndProse/0.1 (student project)")
    ol = CachedHttp(ua, min_interval=0.35)
    google = None
    if not args.no_google and os.environ.get("GOOGLE_BOOKS_API_KEY"):
        google = CachedHttp(ua, min_interval=0.2)
    elif not args.no_google:
        log("GOOGLE_BOOKS_API_KEY not set: continuing with Open Library only.")

    log("Collecting candidates from Open Library…")
    candidates = collect_candidates(ol, args.per_genre)

    log(f"Enriching {len(candidates)} works…")
    records, dropped = [], 0
    for i, (key, doc) in enumerate(candidates.items(), 1):
        try:
            rec = build_record(key, doc, ol, google)
        except QuotaExceeded:
            log("Google Books quota reached: continuing with Open Library only (re-run tomorrow to fill gaps).")
            google = None
            rec = build_record(key, doc, ol, None)
        if rec:
            records.append(rec)
        else:
            dropped += 1
        if i % 50 == 0:
            log(f"  {i}/{len(candidates)}  kept={len(records)} dropped={dropped} "
                f"live requests: OL={ol.live_requests} Google={google.live_requests if google else '-'}")

    records = deduplicate(records)
    add_popularity(records)
    for r in records:
        r.pop("readinglogCount", None)

    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT.write_text(json.dumps(records, ensure_ascii=False, indent=1), encoding="utf-8")

    genre_counts = Counter(g for r in records for g in r["genres"])
    sources = Counter(r["descriptionSource"] for r in records)
    log(f"\nWrote {len(records)} books to {OUTPUT.relative_to(ROOT)} (dropped {dropped} without usable descriptions)")
    log("Books per genre:", dict(sorted(genre_counts.items())))
    log("Description sources:", dict(sources))
    log("With ISBN-13:", sum(1 for r in records if r["isbn13"]), " with page count:", sum(1 for r in records if r["pageCount"]),
        " with rating:", sum(1 for r in records if r["averageRating"] is not None))


if __name__ == "__main__":
    main()

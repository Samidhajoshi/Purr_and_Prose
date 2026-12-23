"""
Track A, step 1 — turn goodbooks-10k ratings into reading histories over *our* catalogue.

Source: goodbooks-10k (Zajac, 2017), CC BY-SA 4.0, https://github.com/zygmuntz/goodbooks-10k
        ~6M real 1–5 star ratings from 53,424 Goodreads readers on the 10,000 most-rated books.
        Downloaded into ml-service/data/raw/ (git-ignored; not redistributed with this repo).

Why real ratings instead of generated users: histories generated from "favourite genres" would make any
genre-matching recommender look good by construction. Real readers' co-reading patterns are an
independent test.

Matching goodbooks books -> catalogue books:
  1. ISBN-10 (goodbooks drops leading zeros, so pad; its ISBN-13 column is a lossy float and is ignored)
  2. normalised title + normalised first author, after removing the series suffix "(Series, #1)"
  3. normalised title alone, only when the title is unique in both datasets AND at least one author
     name token is shared (rejects 'Origin (Lux, #4)' by Armentrout -> 'Origin' by Dan Brown)
Each step only uses matches that are one-to-one.

Output: ml-service/data/histories.csv  (user_id, book_key, rating)   book_key = Open Library work id
        ml-service/data/mapping.csv    (goodbooks_id, book_key, method, gb_title, our_title)
"""
from __future__ import annotations

import argparse
import json
import re
import sys
from collections import Counter
from pathlib import Path

import pandas as pd

ML_ROOT = Path(__file__).resolve().parent.parent
PROJECT_ROOT = ML_ROOT.parent
sys.path.insert(0, str(PROJECT_ROOT / "ingestion"))
from common import normalize_author, normalize_title  # noqa: E402  (shared with the catalogue builder)

RAW = ML_ROOT / "data" / "raw"
OUT = ML_ROOT / "data"
CATALOGUE = PROJECT_ROOT / "database" / "seed" / "catalogue.json"

_SERIES = re.compile(r"\s*\([^)]*#\s*[\d.]+[^)]*\)\s*$")


def strip_series(title: str) -> str:
    """'The Hunger Games (The Hunger Games, #1)' -> 'The Hunger Games'."""
    return _SERIES.sub("", title or "").strip()


def first_author(authors: str) -> str:
    return (authors or "").split(",")[0].strip()


def author_tokens(names: list[str]) -> set[str]:
    """Name tokens of 3+ letters: 'J. Sheridan Le Fanu' -> {'sheridan', 'fanu'}."""
    return {t for n in names for t in normalize_author(n).split() if len(t) >= 3}


def _one_to_one(pairs: list[tuple[int, str]]) -> dict[int, str]:
    """Keep only pairs where both sides occur exactly once."""
    left = Counter(g for g, _ in pairs)
    right = Counter(k for _, k in pairs)
    return {g: k for g, k in pairs if left[g] == 1 and right[k] == 1}


def build_mapping(gb: pd.DataFrame, catalogue: list[dict]) -> pd.DataFrame:
    by_isbn10 = {b["isbn10"]: b["olWorkId"] for b in catalogue if b.get("isbn10")}
    by_title_author: dict[tuple[str, str], list[str]] = {}
    by_title: dict[str, list[str]] = {}
    authors_of = {b["olWorkId"]: author_tokens([a["name"] for a in b["authors"]]) for b in catalogue}
    for b in catalogue:
        t = normalize_title(b["title"])
        a = normalize_author(b["authors"][0]["name"]) if b["authors"] else ""
        by_title_author.setdefault((t, a), []).append(b["olWorkId"])
        by_title.setdefault(t, []).append(b["olWorkId"])

    titles = {b["olWorkId"]: b["title"] for b in catalogue}
    mapping: dict[int, tuple[str, str]] = {}

    def claim(found: dict[int, str], method: str) -> None:
        taken = {k for k, _ in mapping.values()}
        for g, k in found.items():
            if g not in mapping and k not in taken:
                mapping[g] = (k, method)
                taken.add(k)

    # 1. ISBN-10
    pairs = []
    for row in gb.itertuples():
        isbn = str(row.isbn).strip() if isinstance(row.isbn, str) else ""
        if isbn and isbn.lower() != "nan":
            key = by_isbn10.get(isbn.zfill(10).upper())
            if key:
                pairs.append((row.book_id, key))
    claim(_one_to_one(pairs), "isbn10")

    # 2. title + first author (try both the original title and the edition title)
    pairs = []
    gb_title_counts: Counter[str] = Counter()
    for row in gb.itertuples():
        author = normalize_author(first_author(row.authors))
        seen = set()
        for raw in (row.original_title, row.title):
            if not isinstance(raw, str) or not raw.strip():
                continue
            t = normalize_title(strip_series(raw))
            if t in seen:
                continue
            seen.add(t)
            gb_title_counts[t] += 1
            keys = by_title_author.get((t, author), [])
            if len(keys) == 1:
                pairs.append((row.book_id, keys[0]))
    claim(_one_to_one(list(set(pairs))), "title+author")

    # 3. unique title on both sides (catches author-name variants such as 'Lewis Carroll' vs 'Charles Dodgson')
    pairs = []
    for row in gb.itertuples():
        raw = row.original_title if isinstance(row.original_title, str) and row.original_title.strip() else row.title
        t = normalize_title(strip_series(raw))
        keys = by_title.get(t, [])
        if len(keys) == 1 and gb_title_counts[t] == 1 and len(t) >= 6:
            if author_tokens((row.authors or "").split(",")) & authors_of[keys[0]]:
                pairs.append((row.book_id, keys[0]))
    claim(_one_to_one(pairs), "title-only")

    gb_titles = gb.set_index("book_id")["title"].to_dict()
    return pd.DataFrame(
        [(g, k, m, gb_titles[g], titles[k]) for g, (k, m) in sorted(mapping.items())],
        columns=["goodbooks_id", "book_key", "method", "gb_title", "our_title"],
    )


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--min-ratings", type=int, default=10,
                        help="keep readers with at least this many ratings on catalogue books")
    args = parser.parse_args()

    catalogue = json.loads(CATALOGUE.read_text(encoding="utf-8"))
    gb = pd.read_csv(RAW / "books.csv", dtype={"isbn": str})
    mapping = build_mapping(gb, catalogue)
    mapping.to_csv(OUT / "mapping.csv", index=False)
    print(f"Mapped {len(mapping)} of {len(catalogue)} catalogue books to goodbooks-10k "
          f"({dict(Counter(mapping['method']))})")

    ratings = pd.read_csv(RAW / "ratings.csv")
    ratings = ratings.merge(mapping[["goodbooks_id", "book_key"]], left_on="book_id", right_on="goodbooks_id")
    ratings = ratings.drop_duplicates(["user_id", "book_key"], keep="last")
    per_user = ratings.groupby("user_id").size()
    keep = per_user[per_user >= args.min_ratings].index
    histories = ratings[ratings["user_id"].isin(keep)][["user_id", "book_key", "rating"]]
    histories.to_csv(OUT / "histories.csv", index=False)

    sizes = histories.groupby("user_id").size()
    print(f"Readers kept: {len(keep):,} (>= {args.min_ratings} ratings on catalogue books); "
          f"ratings: {len(histories):,}; per reader median {int(sizes.median())}, "
          f"p90 {int(sizes.quantile(0.9))}; positive (>=4): {(histories['rating'] >= 4).mean():.0%}")


if __name__ == "__main__":
    main()

"""
Track B, step 2 — representative text for the reading-level classifier, from Project Gutenberg.

Descriptions are marketing copy written by someone other than the author, so their readability says little
about the book. For public-domain books we can measure the book itself.

Access follows Project Gutenberg's robot policy (https://www.gutenberg.org/policy/robot_access.html):
  * matching uses the machine-readable catalogue pg_catalog.csv (public domain), not the website
  * texts come from the official mirror gutenberg.pglaf.org, one request every 2 seconds, cached on disk

Outputs (git-ignored): data/texts/<book_key>.txt and data/gutenberg_matches.csv
"""
from __future__ import annotations

import argparse
import json
import re
import sys
import time
import urllib.request
from pathlib import Path

import pandas as pd

ML_ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ML_ROOT.parent / "ingestion"))
from common import normalize_author, normalize_title  # noqa: E402

RAW = ML_ROOT / "data" / "raw"
TEXTS = ML_ROOT / "data" / "texts"
SEED_FILE = ML_ROOT.parent / "database" / "seed" / "catalogue.json"
MIRROR = "https://gutenberg.pglaf.org/cache/epub/{id}/pg{id}.txt"
USER_AGENT = "PurrAndProse-research/0.1 (student project; reading-level study)"

_VERSE = re.compile(r"\b(poetry|poems|sonnets|verse|epic poetry|ballads)\b", re.I)
_DRAMA = re.compile(r"\b(drama|tragedies|comedies|plays)\b", re.I)


def form_of(subjects: str) -> str:
    """PROSE / VERSE / DRAMA from Gutenberg's Library-of-Congress subject headings."""
    s = subjects or ""
    if _DRAMA.search(s):
        return "DRAMA"
    if _VERSE.search(s):
        return "VERSE"
    return "PROSE"


def author_matches(our_name: str, pg_authors: str) -> bool:
    """Surname must match; if we know a given name (3+ letters), one of them must match too."""
    tokens = normalize_author(our_name).split()
    if not tokens:
        return False
    pg = set(normalize_author(pg_authors or "").split())
    surname, given = tokens[-1], [t for t in tokens[:-1] if len(t) >= 3 and t not in {"sir", "lady"}]
    return surname in pg and (not given or any(t in pg for t in given))


def match_catalogue(catalogue: list[dict], pg: pd.DataFrame) -> pd.DataFrame:
    pg = pg[(pg["Type"] == "Text") & (pg["Language"] == "en")].copy()
    pg["norm_title"] = pg["Title"].fillna("").map(lambda t: normalize_title(re.split(r"[\r\n]|;|:\s", t)[0]))
    by_title: dict[str, list] = {}
    for row in pg.itertuples():
        by_title.setdefault(row.norm_title, []).append(row)

    rows = []
    for b in catalogue:
        title = normalize_title(re.split(r";|:\s", b["title"])[0])
        authors = [a["name"] for a in b["authors"] if a["name"].strip()]
        hits = [c for c in by_title.get(title, []) if any(author_matches(a, c.Authors) for a in authors[:1])]
        if not hits:
            continue
        best = min(hits, key=lambda c: int(c._1))  # lowest number = the long-standing main transcription
        rows.append({"book_key": b["olWorkId"], "title": b["title"], "author": authors[0],
                     "pg_id": int(best._1), "form": form_of(best.Subjects), "pg_subjects": best.Subjects})
    return pd.DataFrame(rows)


def download(pg_id: int, dest: Path, delay: float) -> bool:
    if dest.exists():
        return False
    req = urllib.request.Request(MIRROR.format(id=pg_id), headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=60) as res:
        dest.write_bytes(res.read())
    time.sleep(delay)
    return True


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--delay", type=float, default=2.0, help="seconds between mirror requests")
    ap.add_argument("--match-only", action="store_true")
    args = ap.parse_args()

    catalogue = json.loads(SEED_FILE.read_text(encoding="utf-8"))
    matches = match_catalogue(catalogue, pd.read_csv(RAW / "pg_catalog.csv", dtype=str))
    print(f"Matched {len(matches)} catalogue books to Project Gutenberg: {matches['form'].value_counts().to_dict()}")
    if args.match_only:
        matches.to_csv(ML_ROOT / "data" / "gutenberg_matches.csv", index=False)
        return

    TEXTS.mkdir(parents=True, exist_ok=True)
    fetched, words = 0, []
    for row in matches.itertuples():
        path = TEXTS / f"{row.book_key}.txt"
        try:
            fetched += download(row.pg_id, path, args.delay)
        except Exception as e:  # keep going; a missing text just means low-confidence classification later
            print(f"  ! {row.title} (PG {row.pg_id}): {e}")
        words.append(len(path.read_text(encoding="utf-8", errors="replace").split()) if path.exists() else 0)
    matches["words"] = words
    matches.to_csv(ML_ROOT / "data" / "gutenberg_matches.csv", index=False)
    print(f"Downloaded {fetched} new texts; {sum(w > 0 for w in words)} available, "
          f"median {int(pd.Series([w for w in words if w]).median()):,} words")


if __name__ == "__main__":
    main()

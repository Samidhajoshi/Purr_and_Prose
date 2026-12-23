"""
Track B, step 1 — create the blank labelling sheet (evaluation/labels/reading_levels.csv).

The 50 books were chosen to span the range the app serves: children's classics, mainstream fiction, dense
literary and philosophical prose, and 10 modern books that have no public-domain text (to measure the
description-only fallback). Choosing a spread is a judgement about *coverage*; the labels themselves must
come from people, without looking at the classifier's output. See evaluation/labels/README.md.

Rows are shuffled so the sheet's order does not hint at a level. Re-running never overwrites labels.
"""
from __future__ import annotations

import json
import random
import sys
from pathlib import Path

import pandas as pd

ML_ROOT = Path(__file__).resolve().parent.parent
SHEET = Path(__file__).resolve().parent / "labels" / "reading_levels.csv"
SEED_FILE = ML_ROOT.parent / "database" / "seed" / "catalogue.json"
MATCHES = ML_ROOT / "data" / "gutenberg_matches.csv"

GUTENBERG_TITLES = [
    # written for younger readers
    "The Tale of Peter Rabbit", "The Wonderful Wizard of Oz", "Alice's Adventures in Wonderland", "Peter Pan",
    "The Secret Garden", "A Little Princess", "Black Beauty", "The Railway Children", "The Jungle Book",
    "The Wind in the Willows", "Anne of Green Gables", "Treasure Island", "The Call of the Wild",
    # mainstream fiction
    "The Mysterious Affair at Styles", "The Murder of Roger Ackroyd", "The Secret Adversary",
    "The Hound of the Baskervilles", "A Study in Scarlet", "The Time Machine", "Around the World in Eighty Days",
    "The Great Gatsby", "The Strange Case of Dr. Jekyll and Mr. Hyde", "Dracula", "The Thirty-Nine Steps",
    "Three Men in a Boat (to say nothing of the dog)", "Anthem", "Adventures of Huckleberry Finn", "A Christmas Carol",
    # dense or demanding prose
    "Pride and Prejudice", "Wuthering Heights", "Moby Dick", "Heart of Darkness", "Middlemarch", "Ulysses",
    "Mrs. Dalloway", "Leviathan", "Beyond Good and Evil", "On Liberty", "Frankenstein; or, The Modern Prometheus",
    "The Scarlet Letter",
]
MODERN_TITLES = [
    "Charlotte's Web", "Holes", "Matilda", "Harry Potter and the Philosopher's Stone", "The Hunger Games",
    "To Kill a Mockingbird", "1984", "The Road", "Beloved", "A Brief History of Time",
]


def main() -> None:
    if SHEET.exists() and (pd.read_csv(SHEET, dtype=str)["label"].fillna("") != "").any():
        sys.exit(f"{SHEET.name} already has labels; not overwriting.")
    catalogue = {b["title"]: b for b in json.loads(SEED_FILE.read_text(encoding="utf-8"))}
    matches = pd.read_csv(MATCHES).set_index("book_key")
    rows = []
    for title in GUTENBERG_TITLES + MODERN_TITLES:
        b = catalogue[title]
        key = b["olWorkId"]
        pg = int(matches.loc[key, "pg_id"]) if key in matches.index else None
        rows.append({
            "book_key": key, "title": title, "author": b["authors"][0]["name"], "year": b.get("publicationYear"),
            "text_for_classifier": "full text (Project Gutenberg)" if pg else "description only",
            "read_a_sample": f"https://www.gutenberg.org/ebooks/{pg}" if pg else f"https://openlibrary.org/works/{key}",
            "label": "", "second_label": "", "notes": "",
        })
    random.Random(7).shuffle(rows)
    SHEET.parent.mkdir(parents=True, exist_ok=True)
    pd.DataFrame(rows).to_csv(SHEET, index=False)
    print(f"Wrote {len(rows)} books to {SHEET.relative_to(ML_ROOT)}")


if __name__ == "__main__":
    main()

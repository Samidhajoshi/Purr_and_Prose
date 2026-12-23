"""
Build the co-reading neighbour list the live service uses for the "history" signal.

Input : data/histories.csv (evaluation/prepare_histories.py) — goodbooks-10k ratings mapped to our catalogue
Output: artifacts/coread_neighbours.csv  (book_key, neighbour_key, similarity), keyed by Open Library work id
        artifacts/coread_neighbours.json (provenance)

Licence: derived from goodbooks-10k (Zajac 2017), CC BY-SA 4.0 — the derived file carries the same licence and
attribution. It is git-ignored; rebuild it with:  python -m scripts.build_coread
"""
from __future__ import annotations

import json
import sys
from datetime import date
from pathlib import Path

import pandas as pd

ML_ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ML_ROOT))
from app.catalogue import books_from_seed  # noqa: E402
from app.similarity import CoReadIndex  # noqa: E402

SEED_FILE = ML_ROOT.parent / "database" / "seed" / "catalogue.json"
OUT = ML_ROOT / "artifacts"


def main() -> None:
    histories = pd.read_csv(ML_ROOT / "data" / "histories.csv")
    liked = histories[histories["rating"] >= 4]
    ids = [b.id for b in books_from_seed(SEED_FILE)]
    index = CoReadIndex.from_ratings(ids, zip(liked["user_id"], liked["book_key"]))
    OUT.mkdir(exist_ok=True)
    triplets = index.to_triplets()
    pd.DataFrame(triplets, columns=["book_key", "neighbour_key", "similarity"]).to_csv(OUT / "coread_neighbours.csv", index=False)
    meta = {
        "built": date.today().isoformat(), "readers": int(liked["user_id"].nunique()), "positive_ratings": len(liked),
        "books_with_neighbours": index.coverage, "pairs": len(triplets), "neighbours_per_book": 50, "shrinkage": 10,
        "source": "goodbooks-10k, https://github.com/zygmuntz/goodbooks-10k",
        "licence": "CC BY-SA 4.0 (derived data, same licence)",
    }
    (OUT / "coread_neighbours.json").write_text(json.dumps(meta, indent=2), encoding="utf-8")
    print(f"{meta['books_with_neighbours']} books with co-reading neighbours from {meta['readers']:,} readers "
          f"-> artifacts/coread_neighbours.csv ({len(triplets):,} pairs)")


if __name__ == "__main__":
    main()

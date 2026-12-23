"""
Track A, steps 2–6 — offline evaluation of the recommenders on real reading histories.

Protocol
  * Readers: goodbooks-10k users with >= 10 ratings on catalogue books (prepare_histories.py).
  * Sample (seeded): DEV readers tune the hybrid weights, separate TEST readers report the results.
    Nothing is tuned on TEST.
  * Per reader, a random 20% of their ratings is held out. Relevant = held-out books rated 4 or 5.
    The remaining 80% is the reader's library: READ entries with their star ratings.
  * Co-reading similarity and popularity are computed from training data only (all non-sampled readers
    plus the 80% of sampled readers), so held-out ratings never leak into any model.
  * Simulated onboarding: favourite genres = the reader's 3 most-liked genres in training; favourite authors =
    authors with 2+ liked training books. Reading levels are unknown for these readers, so the level signal is
    neutral offline and is not evaluated here.
  * Candidates: the 642 catalogue books that exist in goodbooks (only they can be relevant), minus the
    reader's training books.

Metrics: Precision@10, Recall@10, NDCG@10 (mean over readers, 95% bootstrap CI), catalogue coverage@10.
Output: evaluation/results/recommender.json and a Markdown table on stdout.
"""
from __future__ import annotations

import argparse
import itertools
import json
import sys
import time
from collections import Counter
from dataclasses import replace
from pathlib import Path

import numpy as np
import pandas as pd

ML_ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ML_ROOT))
from app.catalogue import GENRE_NAMES, books_from_seed  # noqa: E402
from app.domain import Interaction, UserProfile  # noqa: E402
from app.recommender import SIGNALS, GenreRecommender, HybridRecommender, PopularityRecommender, Weights  # noqa: E402
from app.similarity import ContentIndex, CoReadIndex  # noqa: E402
from evaluation.metrics import (bootstrap_ci, catalogue_coverage, ndcg_at_k, paired_bootstrap_diff,  # noqa: E402
                                precision_at_k, recall_at_k)

DATA = ML_ROOT / "data"
RESULTS = Path(__file__).resolve().parent / "results"
SEED_FILE = ML_ROOT.parent / "database" / "seed" / "catalogue.json"
K = 10


def split_readers(histories: pd.DataFrame, n_dev: int, n_test: int, holdout: float, seed: int):
    rng = np.random.default_rng(seed)
    readers = histories["user_id"].unique()
    rng.shuffle(readers)
    chosen = readers[: n_dev + n_test]
    roles = {u: ("dev" if i < n_dev else "test") for i, u in enumerate(chosen)}

    train_rows, held = [], {}
    for user, g in histories[histories["user_id"].isin(roles)].groupby("user_id"):
        idx = rng.permutation(len(g))
        n_hold = max(2, int(round(len(g) * holdout)))
        test_part, train_part = g.iloc[idx[:n_hold]], g.iloc[idx[n_hold:]]
        relevant = set(test_part.loc[test_part["rating"] >= 4, "book_key"])
        if relevant:
            held[user] = relevant
        train_rows.append(train_part)
    others = histories[~histories["user_id"].isin(roles)]
    train = pd.concat([others, *train_rows], ignore_index=True)
    dev = [u for u in chosen if roles[u] == "dev" and u in held]
    test = [u for u in chosen if roles[u] == "test" and u in held]
    return train, held, dev, test


def profile_for(rows: pd.DataFrame, books_by_id: dict) -> UserProfile:
    interactions = [Interaction(r.book_key, "READ", int(r.rating)) for r in rows.itertuples()]
    liked = rows.loc[rows["rating"] >= 4, "book_key"]
    genre_counts = Counter(g for b in liked for g in books_by_id[b].genres)
    author_counts = Counter(a.key for b in liked for a in books_by_id[b].authors)
    return UserProfile(
        favourite_genres=frozenset(g for g, _ in genre_counts.most_common(3)),
        favourite_authors=frozenset(a for a, c in author_counts.items() if c >= 2),
        interactions=interactions,
    )


def evaluate(rankings: dict, held: dict, users: list, universe: int) -> dict:
    p = [precision_at_k(rankings[u], held[u], K) for u in users]
    r = [recall_at_k(rankings[u], held[u], K) for u in users]
    n = [ndcg_at_k(rankings[u], held[u], K) for u in users]
    out = {"per_user": {"precision": p, "recall": r, "ndcg": n}}
    for name, vals in (("precision@10", p), ("recall@10", r), ("ndcg@10", n)):
        lo, hi = bootstrap_ci(vals)
        out[name] = {"mean": float(np.mean(vals)), "ci95": [lo, hi]}
    out["coverage@10"] = catalogue_coverage([rankings[u] for u in users], universe, K)
    return out


def rank_from_components(mask: np.ndarray, comps: np.ndarray, weights: np.ndarray, popularity: np.ndarray,
                         ids: list, tiebreak: float = 0.02, diversify=None) -> list:
    score = comps @ weights + tiebreak * popularity
    score = np.where(mask, score, -np.inf)
    order = np.argsort(-score, kind="stable")
    order = diversify(order[: int(mask.sum())], K) if diversify else order[:K]
    return [ids[i] for i in order]


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--dev", type=int, default=1000)
    ap.add_argument("--test", type=int, default=2000)
    ap.add_argument("--holdout", type=float, default=0.2)
    ap.add_argument("--seed", type=int, default=42)
    args = ap.parse_args()
    t0 = time.time()

    books = books_from_seed(SEED_FILE)
    books_by_id = {b.id: b for b in books}
    histories = pd.read_csv(DATA / "histories.csv")
    mapped = set(histories["book_key"].unique())
    unmapped = [b.id for b in books if b.id not in mapped]

    train, held, dev, test = split_readers(histories, args.dev, args.test, args.holdout, args.seed)
    positives = train[train["rating"] >= 4]
    counts = Counter(positives["book_key"])
    print(f"Readers: dev {len(dev)}, test {len(test)} (with >= 1 relevant held-out book); "
          f"training ratings {len(train):,}; candidate universe {len(mapped)} books")

    content = ContentIndex(books)
    coread = CoReadIndex.from_ratings(content.ids, zip(positives["user_id"], positives["book_key"]))
    top = max(counts.values())
    popularity = np.array([counts.get(b.id, 0) / top for b in books])
    # The hybrid's popularity tie-break uses training popularity offline (the live service uses the catalogue's).
    eval_books = [replace(b, popularity=float(p)) for b, p in zip(books, popularity)]
    hybrid = HybridRecommender(eval_books, content, coread, genre_names=GENRE_NAMES)
    ids = content.ids

    train_by_user = {u: g for u, g in train[train["user_id"].isin(set(dev) | set(test))].groupby("user_id")}
    profiles = {u: profile_for(train_by_user[u], books_by_id) for u in dev + test}

    print("Scoring signals per reader ...")
    comps = {u: hybrid.components(profiles[u], exclude=unmapped) for u in dev + test}

    # ---- tune weights on DEV (level weight stays 0.10: the signal is neutral offline) -----------------------
    grid = []
    steps = np.round(np.arange(0, 0.91, 0.05), 2)
    for c, p in itertools.product(steps, steps):
        h = round(0.9 - c - p, 2)
        if h < 0:
            continue
        w = np.array([c, p, h, 0.10])
        ranks = {u: rank_from_components(*comps[u], w, popularity, ids) for u in dev}
        grid.append((float(np.mean([ndcg_at_k(ranks[u], held[u], K) for u in dev])), (c, p, h, 0.10)))
    grid.sort(reverse=True)
    tuned = grid[0][1]
    tuned = tuple(float(x) for x in tuned)
    print("DEV grid, best 5 (content, preference, history, level):")
    for score, w in grid[:5]:
        print(f"  NDCG@10 {score:.4f}  {tuple(float(x) for x in w)}")

    # ---- evaluate on TEST ----------------------------------------------------------------------------------
    spec = Weights().as_dict()
    pop_rec, genre_rec = PopularityRecommender(ids, counts), GenreRecommender(books, counts)
    methods = {
        "Popularity": lambda u: pop_rec.rank(profiles[u], K, unmapped),
        "Genre match": lambda u: genre_rec.rank(profiles[u], K, unmapped),
        "Content only (TF-IDF)": lambda u: rank_from_components(*comps[u], np.array([1, 0, 0, 0.0]), popularity, ids),
        "Preference only": lambda u: rank_from_components(*comps[u], np.array([0, 1, 0, 0.0]), popularity, ids),
        "History only": lambda u: rank_from_components(*comps[u], np.array([0, 0, 1, 0.0]), popularity, ids),
        "Hybrid (spec weights)": lambda u: rank_from_components(*comps[u], np.array([spec[s] for s in SIGNALS]), popularity, ids),
        "Hybrid (tuned on dev)": lambda u: rank_from_components(*comps[u], np.array(tuned), popularity, ids),
        "Hybrid (spec) + author cap 2": lambda u: rank_from_components(*comps[u], np.array([spec[s] for s in SIGNALS]),
                                                                      popularity, ids, diversify=hybrid.diversify),
        "Hybrid (tuned) + author cap 2": lambda u: rank_from_components(*comps[u], np.array(tuned), popularity, ids,
                                                                       diversify=hybrid.diversify),
    }
    for s in SIGNALS[:3]:  # ablations of the spec-weighted hybrid
        w = np.array([0.0 if x == s else spec[x] for x in SIGNALS])
        methods[f"Hybrid without {s}"] = (lambda w: lambda u: rank_from_components(*comps[u], w, popularity, ids))(w)

    results = {}
    for name, fn in methods.items():
        rankings = {u: fn(u) for u in test}
        results[name] = evaluate(rankings, held, test, len(mapped))

    # ---- report ----------------------------------------------------------------------------------------------
    def fmt(m):
        return f"{m['mean']:.4f} [{m['ci95'][0]:.4f}, {m['ci95'][1]:.4f}]"

    print(f"\n| Method | Precision@10 | Recall@10 | NDCG@10 | Coverage@10 |\n|---|---|---|---|---|")
    for name, r in results.items():
        print(f"| {name} | {fmt(r['precision@10'])} | {fmt(r['recall@10'])} | {fmt(r['ndcg@10'])} | {r['coverage@10']:.1%} |")

    baseline = max(("Popularity", "Genre match"), key=lambda m: results[m]["ndcg@10"]["mean"])
    diffs = {}
    print()
    for name, other in (("Hybrid (spec weights)", baseline), ("Hybrid (tuned on dev)", baseline),
                        ("Hybrid (tuned on dev)", "History only"), ("Hybrid (tuned on dev)", "Hybrid (spec weights)"),
                        ("Hybrid (tuned) + author cap 2", "Hybrid (tuned on dev)")):
        d = paired_bootstrap_diff(results[name]["per_user"]["ndcg"], results[other]["per_user"]["ndcg"])
        diffs[f"{name} vs {other}"] = {"ndcg_diff": d[0], "ci95": [d[1], d[2]]}
        print(f"{name} − {other}: NDCG@10 {d[0]:+.4f}, 95% CI [{d[1]:+.4f}, {d[2]:+.4f}]")

    RESULTS.mkdir(exist_ok=True)
    summary = {
        "protocol": {"dev_readers": len(dev), "test_readers": len(test), "holdout": args.holdout, "seed": args.seed,
                     "candidate_books": len(mapped), "k": K, "relevance": "held-out rating >= 4"},
        "tuned_weights": dict(zip(SIGNALS, tuned)),
        "spec_weights": spec,
        "dev_grid_top5": [{"ndcg@10": s, "weights": dict(zip(SIGNALS, w))} for s, w in grid[:5]],
        "results": {k: {m: v for m, v in r.items() if m != "per_user"} for k, r in results.items()},
        "paired_differences": diffs,
    }
    (RESULTS / "recommender.json").write_text(json.dumps(summary, indent=2), encoding="utf-8")
    print(f"\nSaved evaluation/results/recommender.json in {time.time() - t0:.0f}s")


if __name__ == "__main__":
    main()

"""Ranking and classification metrics, with bootstrap confidence intervals over users / books."""
from __future__ import annotations

from collections.abc import Hashable, Sequence

import numpy as np


def precision_at_k(ranked: Sequence[Hashable], relevant: set, k: int = 10) -> float:
    return sum(1 for b in ranked[:k] if b in relevant) / k


def recall_at_k(ranked: Sequence[Hashable], relevant: set, k: int = 10) -> float:
    return sum(1 for b in ranked[:k] if b in relevant) / len(relevant) if relevant else 0.0


def ndcg_at_k(ranked: Sequence[Hashable], relevant: set, k: int = 10) -> float:
    """Binary-relevance NDCG: hits near the top count more; 1.0 means all top slots hold relevant books."""
    dcg = sum(1.0 / np.log2(r + 2) for r, b in enumerate(ranked[:k]) if b in relevant)
    ideal = sum(1.0 / np.log2(r + 2) for r in range(min(k, len(relevant))))
    return dcg / ideal if ideal else 0.0


def catalogue_coverage(all_rankings: Sequence[Sequence[Hashable]], catalogue_size: int, k: int = 10) -> float:
    """Share of the catalogue that appears in at least one user's top-k (low = everyone sees the same books)."""
    return len({b for r in all_rankings for b in r[:k]}) / catalogue_size


def bootstrap_ci(values: Sequence[float], n_resamples: int = 2000, seed: int = 0, level: float = 0.95) -> tuple[float, float]:
    """Percentile bootstrap CI of the mean."""
    v = np.asarray(values, dtype=float)
    rng = np.random.default_rng(seed)
    means = v[rng.integers(0, len(v), size=(n_resamples, len(v)))].mean(axis=1)
    alpha = (1 - level) / 2
    return float(np.quantile(means, alpha)), float(np.quantile(means, 1 - alpha))


def paired_bootstrap_diff(a: Sequence[float], b: Sequence[float], n_resamples: int = 2000, seed: int = 0) -> tuple[float, float, float]:
    """Mean of (a − b) over the same users, with a 95% CI. If the CI excludes 0 the difference is unlikely to be noise."""
    d = np.asarray(a, dtype=float) - np.asarray(b, dtype=float)
    lo, hi = bootstrap_ci(d, n_resamples, seed)
    return float(d.mean()), lo, hi


# ---------------------------------------------------------------------------------------------- classification


def confusion_matrix(y_true: Sequence[str], y_pred: Sequence[str], labels: Sequence[str]) -> np.ndarray:
    idx = {l: i for i, l in enumerate(labels)}
    m = np.zeros((len(labels), len(labels)), dtype=int)
    for t, p in zip(y_true, y_pred):
        m[idx[t], idx[p]] += 1
    return m


def quadratic_weighted_kappa(y_true: Sequence[str], y_pred: Sequence[str], labels: Sequence[str]) -> float:
    """Agreement for ordered classes: confusing BEGINNER with ADVANCED costs 4x more than with MEDIUM."""
    o = confusion_matrix(y_true, y_pred, labels).astype(float)
    k = len(labels)
    w = np.array([[(i - j) ** 2 / (k - 1) ** 2 for j in range(k)] for i in range(k)])
    e = np.outer(o.sum(axis=1), o.sum(axis=0)) / o.sum()
    return float(1 - (w * o).sum() / (w * e).sum()) if (w * e).sum() else 1.0


def macro_f1(y_true: Sequence[str], y_pred: Sequence[str], labels: Sequence[str]) -> float:
    m = confusion_matrix(y_true, y_pred, labels)
    f1s = []
    for i in range(len(labels)):
        tp, fp, fn = m[i, i], m[:, i].sum() - m[i, i], m[i, :].sum() - m[i, i]
        f1s.append(2 * tp / (2 * tp + fp + fn) if (2 * tp + fp + fn) else 0.0)
    return float(np.mean(f1s))

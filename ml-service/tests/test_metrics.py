import pytest

from evaluation.metrics import (catalogue_coverage, confusion_matrix, macro_f1, ndcg_at_k, precision_at_k,
                                quadratic_weighted_kappa, recall_at_k)

LEVELS = ["BEGINNER", "MEDIUM", "ADVANCED"]


def test_ranking_metrics_on_a_worked_example():
    ranked = ["a", "x", "b", "y"]
    relevant = {"a", "b", "c"}
    assert precision_at_k(ranked, relevant, 4) == 0.5
    assert recall_at_k(ranked, relevant, 4) == pytest.approx(2 / 3)
    # DCG = 1/log2(2) + 1/log2(4) = 1.5 ; IDCG = 1 + 1/log2(3) + 1/log2(4) = 2.1309
    assert ndcg_at_k(ranked, relevant, 4) == pytest.approx(1.5 / 2.1309, abs=1e-3)
    assert ndcg_at_k(["a", "b", "c"], relevant, 3) == pytest.approx(1.0)


def test_coverage_counts_distinct_books():
    assert catalogue_coverage([["a", "b"], ["b", "c"]], 10, k=2) == 0.3


def test_classification_metrics():
    truth = ["BEGINNER", "MEDIUM", "ADVANCED", "MEDIUM"]
    assert quadratic_weighted_kappa(truth, truth, LEVELS) == pytest.approx(1.0)
    assert confusion_matrix(truth, ["BEGINNER", "ADVANCED", "ADVANCED", "MEDIUM"], LEVELS).tolist() == [[1, 0, 0], [0, 1, 1], [0, 0, 1]]
    # an off-by-two mistake costs more agreement than an off-by-one mistake
    near = quadratic_weighted_kappa(truth, ["MEDIUM", "MEDIUM", "ADVANCED", "MEDIUM"], LEVELS)
    far = quadratic_weighted_kappa(truth, ["ADVANCED", "MEDIUM", "ADVANCED", "MEDIUM"], LEVELS)
    assert near > far
    assert macro_f1(truth, truth, LEVELS) == 1.0

"""API contract tests against an in-memory engine (no database)."""
import pytest
from fastapi.testclient import TestClient

from app.config import Settings, get_settings
from app.domain import Author, Book
from app.engine import Engine, EngineHolder
from app.main import app, get_engine_holder

EASY = "The cat sat on the mat. It was a warm day. The dog came by. They were friends. " * 8


@pytest.fixture
def client(tmp_path):
    settings = Settings(ml_service_api_key="k", artifacts_dir=tmp_path, texts_dir=tmp_path,
                        gutenberg_matches=tmp_path / "none.csv")
    (tmp_path / "coread_neighbours.csv").write_text("book_key,neighbour_key,similarity\nOL1W,OL3W,0.9\n", encoding="utf-8")
    (tmp_path / "OL2W.txt").write_text(EASY * 50, encoding="utf-8")
    books = [
        Book(1, "The Hobbit", "A hobbit and dwarves on a quest for dragon treasure.", ("fantasy",), (Author("jrr tolkien", "J. R. R. Tolkien"),), 300, 0.9),
        Book(2, "Easy Cats", "", ("other",), (Author("a writer", "A. Writer"),), 100, 0.1),
        Book(3, "Murder Express", "A detective solves a murder on a snowbound train. " * 5, ("mystery",), (Author("agatha christie", "Agatha Christie"),), 250, 0.5),
        Book(5, "Tiny", "Too short to judge.", ("other",), (), 50, 0.0),
        Book(4, "The Silmarillion", "Elves, dwarves and a dark lord: the quest for the jewels.", ("fantasy",), (Author("jrr tolkien", "J. R. R. Tolkien"),), 400, 0.4),
    ]
    holder = EngineHolder(lambda: Engine(books, {1: "OL1W", 2: "OL2W", 3: "OL3W", 4: "OL4W", 5: "OL5W"}, settings))
    app.dependency_overrides[get_settings] = lambda: settings
    app.dependency_overrides[get_engine_holder] = lambda: holder
    yield TestClient(app, headers={"X-Service-Key": "k"})
    app.dependency_overrides.clear()


def test_recommend_returns_ranked_books_with_signals_and_reasons(client):
    res = client.post("/recommend", json={"user": {"interactions": [{"bookId": 1, "status": "READ", "rating": 5}]}, "limit": 3})
    assert res.status_code == 200
    body = res.json()
    assert [i["bookId"] for i in body["items"]][0] == 4  # the other Tolkien
    assert 1 not in [i["bookId"] for i in body["items"]]  # already read
    first = body["items"][0]
    assert set(first["signals"]) == {"content", "preference", "history", "level"}
    assert first["reasons"][0]["text"]
    assert body["weights"] == {"content": 0.3, "preference": 0.25, "history": 0.35, "level": 0.1}


def test_coread_artifact_is_mapped_from_open_library_keys_to_db_ids(client):
    res = client.post("/recommend", json={"user": {"interactions": [{"bookId": 1, "status": "READ", "rating": 5}]}, "limit": 3})
    texts = [r["text"] for i in res.json()["items"] for r in i["reasons"]]
    assert "Readers who loved The Hobbit also loved this." in texts


def test_include_read_brings_read_books_back(client):
    res = client.post("/recommend", json={"user": {"interactions": [{"bookId": 1, "status": "READ"}]}, "includeRead": True, "limit": 4})
    assert 1 in [i["bookId"] for i in res.json()["items"]]


def test_invalid_input_is_rejected(client):
    assert client.post("/recommend", json={"user": {"readingLevel": "EXPERT"}}).status_code == 422
    assert client.post("/recommend", json={"user": {"interactions": [{"bookId": 1, "status": "READ", "rating": 9}]}}).status_code == 422


def test_similar_and_unknown_book(client):
    res = client.post("/similar", json={"bookId": 1, "limit": 2})
    assert res.status_code == 200 and 4 not in [i["bookId"] for i in res.json()]  # same author: shown under "More by"
    assert client.post("/similar", json={"bookId": 99}).status_code == 404


def test_classify_prefers_full_text_and_falls_back_to_description(client):
    full = client.post("/classify", json={"bookId": 2}).json()
    assert full["textSource"] == "FULL_TEXT_EXTRACT" and full["level"] == "BEGINNER" and full["method"] == "AUTOMATIC"
    desc = client.post("/classify", json={"bookId": 3}).json()
    assert desc["textSource"] == "DESCRIPTION" and desc["confidence"] <= 0.35
    assert client.post("/classify", json={"bookId": 5}).status_code == 422  # not enough text: no guess


def test_routes_require_the_service_key(client):
    assert client.post("/recommend", json={"user": {}}, headers={"X-Service-Key": "wrong"}).status_code == 401


def test_health_does_not_build_the_engine(client):
    body = client.get("/health").json()
    assert body["status"] == "UP" and body["engineLoaded"] is False


def test_explain_scores_one_book_even_if_it_is_on_the_shelf(client):
    user = {"favouriteAuthors": ["jrr tolkien"], "interactions": [{"bookId": 4, "status": "WANT_TO_READ"}]}
    res = client.post("/explain", json={"user": user, "bookId": 4})
    assert res.status_code == 200
    assert "J. R. R. Tolkien is one of your favourite authors." in [r["text"] for r in res.json()["reasons"]]
    assert client.post("/explain", json={"user": {}, "bookId": 99}).status_code == 404

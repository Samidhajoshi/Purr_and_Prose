import numpy as np
import pytest

from app.domain import Author, Book, Interaction, UserProfile
from app.recommender import (GenreRecommender, HybridRecommender, PopularityRecommender, Settings, Weights,
                             level_compatibility, min_max)
from app.similarity import ContentIndex, CoReadIndex

TOLKIEN, AUSTEN, CHRISTIE, KING = (Author("jrr tolkien", "J. R. R. Tolkien"), Author("jane austen", "Jane Austen"),
                                   Author("agatha christie", "Agatha Christie"), Author("stephen king", "Stephen King"))

BOOKS = [
    Book("hobbit", "The Hobbit", "A hobbit goes on a quest with dwarves to reclaim treasure from a dragon.",
         ("fantasy", "adventure"), (TOLKIEN,), 300, 0.9, "MEDIUM", 0.9),
    Book("lotr", "The Lord of the Rings", "A hobbit carries a ring on a long quest across Middle-earth; dwarves, elves, a dark lord.",
         ("fantasy", "adventure"), (TOLKIEN,), 1100, 0.8, "ADVANCED", 0.9),
    Book("earthsea", "A Wizard of Earthsea", "A young wizard on a quest across islands; dragons and magic.",
         ("fantasy",), (Author("ursula k le guin", "Ursula K. Le Guin"),), 200, 0.5, "MEDIUM", 0.9),
    Book("pride", "Pride and Prejudice", "Elizabeth Bennet and Mr Darcy: manners, marriage and money in England.",
         ("romance", "classics"), (AUSTEN,), 400, 0.9, "ADVANCED", 0.9),
    Book("emma", "Emma", "A young woman in an English village meddles in marriage and matchmaking.",
         ("romance", "classics"), (AUSTEN,), 450, 0.4, "ADVANCED", 0.9),
    Book("orient", "Murder on the Orient Express", "A detective investigates a murder on a snowbound train.",
         ("mystery",), (CHRISTIE,), 250, 0.7, "MEDIUM", 0.9),
    Book("abc", "The ABC Murders", "A detective hunts a serial killer who leaves a railway guide at each murder.",
         ("mystery",), (CHRISTIE,), 250, 0.3, "MEDIUM", 0.9),
    Book("it", "It", "Children face a shape-shifting horror in a small town.",
         ("horror",), (KING,), 1100, 0.6, None, 0.0),
]


def make(weights=None, settings=None, coread_pairs=()):
    content = ContentIndex(BOOKS)
    coread = CoReadIndex.from_ratings(content.ids, coread_pairs) if coread_pairs else None
    return HybridRecommender(BOOKS, content, coread, weights=weights, settings=settings)


def ids(recs):
    return [r.book_id for r in recs]


def test_min_max_of_constant_values_is_zero():
    assert min_max(np.array([0.3, 0.3])).tolist() == [0.0, 0.0]
    assert min_max(np.array([1.0, 3.0, 2.0])).tolist() == [0.0, 1.0, 0.5]


def test_read_dropped_and_shelved_books_are_never_recommended():
    user = UserProfile(interactions=[Interaction("hobbit", "READ", 5), Interaction("pride", "DROPPED"),
                                     Interaction("orient", "WANT_TO_READ")])
    got = ids(make().recommend(user, n=10))
    assert not {"hobbit", "pride", "orient"} & set(got)
    assert len(got) == len(BOOKS) - 3


def test_read_books_can_be_included_on_request():
    user = UserProfile(interactions=[Interaction("hobbit", "READ", 5)])
    assert "hobbit" in ids(make(settings=Settings(exclude_read=False)).recommend(user, n=10))


def test_loved_book_pulls_up_similar_books_and_explains_why():
    user = UserProfile(interactions=[Interaction("hobbit", "READ", 5)])
    recs = make().recommend(user, n=3)
    assert recs[0].book_id == "lotr"  # same author, genres and story words
    texts = " ".join(r.text for r in recs[0].reasons)
    assert "The Hobbit" in texts
    assert recs[0].reasons[0].evidence_book_id == "hobbit"


def test_disliked_books_push_similar_books_down():
    user = UserProfile(interactions=[Interaction("orient", "READ", 5), Interaction("pride", "READ", 1)])
    recs = make().recommend(user, 10)
    assert recs[-1].book_id == "emma"  # the other Austen sinks below books unrelated to either rating
    assert recs[-1].signals["content"] == 0.0 < recs[-2].signals["content"]


def test_favourite_author_is_recommended_and_named_in_the_reason():
    user = UserProfile(favourite_authors=frozenset({"agatha christie"}))
    recs = make().recommend(user, n=2)
    assert set(ids(recs)) == {"orient", "abc"}
    assert any("Agatha Christie is one of your favourite authors." == r.text for r in recs[0].reasons)


def test_cold_start_user_gets_popular_books_with_an_honest_reason():
    recs = make().recommend(UserProfile(), n=2)
    assert ids(recs) == ["hobbit", "pride"]  # popularity tie-break, then catalogue order
    assert recs[0].reasons[0].signal == "popularity"
    assert not any(r.signal == "content" for rec in recs for r in rec.reasons)


def test_coread_signal_explains_with_the_book_readers_shared():
    pairs = [(u, b) for u in range(20) for b in ("orient", "it")]  # mystery readers also loved It
    user = UserProfile(interactions=[Interaction("orient", "READ", 5)])
    recs = make(weights=Weights(content=0, preference=0, history=1, level=0), coread_pairs=pairs).recommend(user, 1)
    assert recs[0].book_id == "it"
    assert recs[0].reasons[0].text == "Readers who loved Murder on the Orient Express also loved this."


def test_strict_level_filtering_keeps_same_level_one_step_up_and_unclassified():
    user = UserProfile(reading_level="BEGINNER")
    got = set(ids(make(settings=Settings(strict_level=True)).recommend(user, n=20)))
    assert got == {"hobbit", "earthsea", "orient", "abc", "it"}  # MEDIUM (one step up) and unknown 'It'


def test_level_compatibility_scale():
    assert level_compatibility("MEDIUM", "MEDIUM") == 1.0
    assert level_compatibility("MEDIUM", "ADVANCED") == 0.6
    assert level_compatibility("MEDIUM", "BEGINNER") == 0.4
    assert level_compatibility("BEGINNER", "ADVANCED") == 0.0
    assert level_compatibility(None, "ADVANCED") == 0.5


def test_signals_are_on_a_zero_to_one_scale():
    user = UserProfile(reading_level="MEDIUM", favourite_genres=frozenset({"fantasy"}),
                       interactions=[Interaction("hobbit", "READ", 5), Interaction("pride", "READ", 2)])
    for rec in make().recommend(user, n=10):
        assert all(0.0 <= v <= 1.0 for v in rec.signals.values())


def test_similar_books_leave_out_the_same_author():
    got = ids(make().similar("hobbit", n=5))
    assert "lotr" not in got and got[0] == "earthsea"


def test_similar_books_exclude_the_book_itself():
    sims = make().similar("orient", n=3, other_authors_only=False)
    assert sims[0].book_id == "abc"
    assert "orient" not in ids(sims)
    assert "Mystery" in sims[0].reasons[0].text


def test_index_order_mismatch_is_rejected():
    content = ContentIndex(BOOKS)
    with pytest.raises(ValueError):
        HybridRecommender(list(reversed(BOOKS)), content)


def test_baselines_skip_books_the_user_already_has():
    user = UserProfile(interactions=[Interaction("hobbit", "READ", 5)])
    counts = {"hobbit": 10, "orient": 8, "lotr": 5}
    assert PopularityRecommender([b.id for b in BOOKS], counts).rank(user, 2) == ["orient", "lotr"]
    assert GenreRecommender(BOOKS, counts).rank(user, 2) == ["lotr", "earthsea"]  # the user's genres first


def test_author_cap_keeps_the_feed_varied():
    tolkien_books = [Book(f"t{i}", f"Tolkien {i}", "A hobbit quest with dwarves and a dragon.", ("fantasy",), (TOLKIEN,), 300, 0.5)
                     for i in range(4)]
    books = BOOKS + tolkien_books
    content = ContentIndex(books)
    user = UserProfile(interactions=[Interaction("hobbit", "READ", 5)])
    capped = [r.book_id for r in HybridRecommender(books, content).recommend(user, n=5)]
    uncapped = [r.book_id for r in HybridRecommender(books, content, settings=Settings(max_per_author=0)).recommend(user, n=5)]
    by_tolkien = lambda ids_: sum(1 for i in ids_ if i == "lotr" or str(i).startswith("t"))  # noqa: E731
    assert by_tolkien(uncapped) >= 4
    assert by_tolkien(capped) == 2

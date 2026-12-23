from common import (clean_description, clean_isbn, isbn10_to_13, isbn13_to_10, normalize_author, normalize_title,
                    pick_isbns)
from genres import genres_for


def test_normalize_title_removes_articles_punctuation_and_accents():
    assert normalize_title("The Hobbit: or, There and Back Again") == "hobbit or there and back again"
    assert normalize_title("Les Misérables") == "les miserables"
    assert normalize_title("Pride & Prejudice") == "pride and prejudice"


def test_normalize_author_collapses_initials():
    assert normalize_author("J.R.R. Tolkien") == normalize_author("J. R. R. Tolkien") == "jrr tolkien"
    assert normalize_author("Gabriel García Márquez") == "gabriel garcia marquez"


def test_isbn_validation_and_conversion():
    assert clean_isbn("0-547-92822-X") == "054792822X"
    assert clean_isbn("9780547928227") == "9780547928227"
    assert clean_isbn("9780547928228") is None          # bad checksum
    assert isbn10_to_13("054792822X") == "9780547928227"
    assert isbn13_to_10("9780547928227") == "054792822X"
    assert isbn13_to_10("9791032305690") is None        # 979 has no ISBN-10


def test_pick_isbns_prefers_english_group():
    assert pick_isbns(["8498388872", "9780807281758"]) == ("0807281751", "9780807281758")
    assert pick_isbns(["garbage"]) == (None, None)


def test_clean_description_strips_markup_and_trailers():
    raw = {"type": "/type/text", "value": "A <b>great</b> [book](https://x.y) about cats.\n----------\nAlso contained in: ..."}
    assert clean_description(raw) == "A great book about cats."
    assert clean_description(None) is None
    assert clean_description("***While en route*** from *Syria*, a **murder**.") == "While en route from Syria, a murder."


def test_secondary_genres_need_two_supporting_subjects():
    # one stray "Adventure stories" tag is not enough...
    assert genres_for(["fantasy"], ["Fantasy fiction", "Adventure stories", "Wizards"]) == ["fantasy"]
    # ...two distinct adventure subjects are
    assert genres_for(["fantasy"], ["Adventure stories", "Action & Adventure"]) == ["fantasy", "adventure"]
    assert genres_for(["other"], ["Horror tales", "Ghost stories"]) == ["horror"]
    assert genres_for(["other"], ["Poetry"]) == ["other"]


def test_omnibus_and_case_fixes():
    from fetch_catalogue import OMNIBUS, fix_case
    assert OMNIBUS.search("Shatter Me Complete Collection")
    assert OMNIBUS.search("Works [37 plays, 6 poems, sonnets]")
    assert OMNIBUS.search("The Complete Sherlock Holmes [4 novels, 56 stories]")
    assert not OMNIBUS.search("The Collector")
    assert fix_case("the words i wish i said") == "The Words I Wish I Said"
    assert fix_case("Of Mice and Men") == "Of Mice and Men"


def test_english_title_only_replaces_foreign_originals():
    from fetch_catalogue import english_title
    ed = lambda t, lang=("eng",): {"docs": [{"title": t, "language": list(lang)}]}
    assert english_title({"title": "Die Verwandlung", "editions": ed("Metamorphosis")}) == "Metamorphosis"
    assert english_title({"title": "Преступление и наказание", "editions": ed("Crime and Punishment")}) == "Crime and Punishment"
    assert english_title({"title": "The Prince", "editions": ed("Machiavelli")}) == "The Prince"
    assert english_title({"title": "Le petit prince", "editions": ed("The Little Prince (Classics)")}) is None
    assert english_title({"title": "Le petit prince", "editions": ed("Le petit prince", ("fre",))}) is None

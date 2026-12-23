import pytest

from app.classifier import ReadingLevelClassifier, TextSample
from app.feature_extractor import count_syllables, readability_features, sample_windows, split_sentences, strip_gutenberg_boilerplate

EASY = ("The cat sat on the mat. It was a warm day. The sun was out. A dog came by. The dog was big and brown. "
        "The cat did not run. She looked at the dog. The dog sat down too. They were friends. ") * 6
HARD = ("Notwithstanding the considerable methodological sophistication characterising contemporary epistemological "
        "investigations, philosophers have persistently encountered fundamental difficulties concerning the "
        "justification of inductive generalisations, particularly when confronted with counterexamples whose "
        "theoretical significance remains controversial among institutional authorities. ") * 6


def test_syllable_heuristic_on_common_words():
    assert [count_syllables(w) for w in ("cat", "table", "beautiful", "readability", "jumped", "the")] == [1, 2, 3, 5, 1, 1]


def test_sentences_are_not_split_after_titles():
    assert len(split_sentences("Mr. Darcy arrived. Dr. Watson left! Did they meet?")) == 3


def test_flesch_orders_easy_and_hard_text_and_matches_the_published_formula():
    easy, hard = readability_features(EASY), readability_features(HARD)
    assert easy.flesch_reading_ease > 90 > 10 > hard.flesch_reading_ease
    expected = 206.835 - 1.015 * easy.avg_sentence_length - 84.6 * easy.avg_syllables_per_word
    assert easy.flesch_reading_ease == pytest.approx(expected)


def test_flesch_is_close_to_textstat():
    textstat = pytest.importorskip("textstat")
    text = ("It was the best of times, it was the worst of times, it was the age of wisdom, it was the age of "
            "foolishness. There were a king with a large jaw and a queen with a plain face, on the throne of England. "
            "In both countries it was clearer than crystal to the lords of the State preserves of loaves and fishes, "
            "that things in general were settled for ever.")
    assert readability_features(text).flesch_reading_ease == pytest.approx(textstat.flesch_reading_ease(text), abs=8)


def test_gutenberg_licence_text_is_removed():
    raw = "Licence blah\n*** START OF THE PROJECT GUTENBERG EBOOK EMMA ***\nChapter 1. Emma.\n*** END OF THE PROJECT GUTENBERG EBOOK EMMA ***\nmore licence"
    assert strip_gutenberg_boilerplate(raw).strip() == "Chapter 1. Emma."


def test_sample_windows_spread_over_the_book():
    text = " ".join(f"Word{i} sentence ends here." for i in range(4000))
    windows = sample_windows(text, n_windows=5, window_words=200)
    assert len(windows) == 5
    assert windows[0] != windows[-1]


def test_easy_and_hard_full_texts_land_in_opposite_bands_with_high_confidence():
    clf = ReadingLevelClassifier()
    easy = clf.classify(TextSample(EASY * 20, "FULL_TEXT_EXTRACT"))
    hard = clf.classify(TextSample(HARD * 20, "FULL_TEXT_EXTRACT"))
    assert (easy.level, hard.level) == ("BEGINNER", "ADVANCED")
    assert easy.confidence > 0.8 and hard.confidence > 0.8
    assert easy.method == "AUTOMATIC" and easy.model_version == "flesch-bands-1.0"


def test_description_only_is_low_confidence_and_says_so():
    pred = ReadingLevelClassifier().classify(TextSample(EASY, "DESCRIPTION"))
    assert pred.confidence <= 0.35
    assert any("description" in n for n in pred.notes)


def test_verse_is_capped_and_flagged():
    pred = ReadingLevelClassifier().classify(TextSample(EASY * 20, "FULL_TEXT_EXTRACT", form="VERSE"))
    assert pred.confidence <= 0.25
    assert any("Verse" in n for n in pred.notes)


def test_no_usable_text_gives_no_prediction():
    assert ReadingLevelClassifier().classify(TextSample("Hi.", "DESCRIPTION")) is None


def test_fit_thresholds_learns_separable_cut_points_and_keeps_prior_on_ties():
    scores = [85, 80, 75, 62, 58, 55, 40, 30]
    labels = ["BEGINNER"] * 3 + ["MEDIUM"] * 3 + ["ADVANCED"] * 2
    hi, lo = ReadingLevelClassifier.fit_thresholds(scores, labels)
    assert 62 < hi <= 75 and 40 < lo <= 55
    assert ReadingLevelClassifier.fit_thresholds([], []) == (70.0, 50.0)


def test_thresholds_round_trip_through_an_artifact(tmp_path):
    path = tmp_path / "levels.json"
    ReadingLevelClassifier((65.0, 45.0), "flesch-calibrated-test").save(path, labelled_books=40)
    clf = ReadingLevelClassifier.load(path)
    assert clf.thresholds == (65.0, 45.0) and clf.model_version == "flesch-calibrated-test"
    assert ReadingLevelClassifier.load(tmp_path / "missing.json").thresholds == (70.0, 50.0)

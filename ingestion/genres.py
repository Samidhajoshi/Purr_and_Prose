"""How each Purr & Prose genre is sourced from Open Library subjects, and how subjects map back to genres."""

# slug -> Open Library search queries used to collect candidates for that genre (in priority order)
GENRE_QUERIES: dict[str, list[str]] = {
    "fantasy": ['subject:"fantasy fiction"', 'subject:"fantasy"'],
    "romance": ['subject:"love stories"', 'subject:"romance"'],
    "mystery": ['subject:"detective and mystery stories"', 'subject:"mystery"'],
    "thriller": ['subject:"thrillers"', 'subject:"suspense"'],
    "science-fiction": ['subject:"science fiction"'],
    "historical-fiction": ['subject:"historical fiction"'],
    "horror": ['subject:"horror tales"', 'subject:"horror"'],
    "self-help": ['subject:"self-help techniques"', 'subject:"self-help"'],
    "philosophy": ['subject:"philosophy"'],
    "classics": ['subject:"classic literature"', 'subject:"classics"'],
    "young-adult": ['subject:"young adult fiction"'],
    "biography": ['subject:"biography"', 'subject:"autobiography"'],
    "adventure": ['subject:"adventure stories"', 'subject:"adventure and adventurers"'],
    "other": ['subject:"poetry"', 'subject:"humor"', 'subject:"essays"'],
}

# keyword (matched inside a lower-cased OL subject) -> genre slug; used to add secondary genres
SUBJECT_KEYWORDS: list[tuple[str, str]] = [
    ("fantasy", "fantasy"),
    ("love stories", "romance"),
    ("romance", "romance"),
    ("detective", "mystery"),
    ("mystery", "mystery"),
    ("thriller", "thriller"),
    ("suspense", "thriller"),
    ("science fiction", "science-fiction"),
    ("historical fiction", "historical-fiction"),
    ("horror", "horror"),
    ("ghost stories", "horror"),
    ("self-help", "self-help"),
    ("self-actualization", "self-help"),
    ("philosophy", "philosophy"),
    ("classic literature", "classics"),
    ("young adult", "young-adult"),
    ("biography", "biography"),
    ("autobiography", "biography"),
    ("adventure", "adventure"),
]

MAX_GENRES_PER_BOOK = 3
# Open Library subjects are crowd-sourced and noisy (e.g. "Watchmen" carries fantasy, mystery and classics tags).
# A secondary genre therefore needs this many distinct supporting subjects; the queried genre always counts.
MIN_SUPPORTING_SUBJECTS = 2


def genres_for(primary: list[str], subjects: list[str]) -> list[str]:
    out = list(dict.fromkeys(primary))
    support: dict[str, int] = {}
    for subject in dict.fromkeys(s.lower().strip() for s in subjects or []):
        for slug in {slug for keyword, slug in SUBJECT_KEYWORDS if keyword in subject}:
            support[slug] = support.get(slug, 0) + 1
    for slug, count in sorted(support.items(), key=lambda kv: -kv[1]):
        if count >= MIN_SUPPORTING_SUBJECTS and slug not in out:
            out.append(slug)
    # "other" is only a fallback bucket: drop it if a real genre was found
    if len(out) > 1 and "other" in out:
        out.remove("other")
    return out[:MAX_GENRES_PER_BOOK]

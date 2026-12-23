"""Shared helpers for catalogue ingestion: env loading, polite cached HTTP, and normalisation."""
from __future__ import annotations

import hashlib
import html
import json
import os
import re
import time
import unicodedata
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CACHE_DIR = Path(__file__).resolve().parent / "cache"


# --------------------------------------------------------------------------- env
def load_env(*files: Path) -> None:
    """Minimal .env reader (KEY=VALUE lines). Existing environment variables win."""
    for f in files:
        if not f.exists():
            continue
        for line in f.read_text(encoding="utf-8").splitlines():
            line = line.strip()
            if not line or line.startswith("#") or "=" not in line:
                continue
            k, v = line.split("=", 1)
            os.environ.setdefault(k.strip(), v.strip().strip('"').strip("'"))


# --------------------------------------------------------------------------- http
class CachedHttp:
    """GET JSON with an on-disk cache and a minimum delay between live requests.

    Secret query parameters (e.g. the Google API key) are excluded from the cache key and never written to disk.
    """

    def __init__(self, user_agent: str, min_interval: float, secret_params: tuple[str, ...] = ("key",)):
        self.user_agent = user_agent
        self.min_interval = min_interval
        self.secret_params = secret_params
        self._last = 0.0
        self.live_requests = 0
        CACHE_DIR.mkdir(parents=True, exist_ok=True)

    def get_json(self, base: str, params: dict, retries: int = 3) -> dict | None:
        public = {k: v for k, v in params.items() if k not in self.secret_params}
        cache_key = hashlib.sha1((base + "?" + urllib.parse.urlencode(sorted(public.items()))).encode()).hexdigest()
        path = CACHE_DIR / f"{cache_key}.json"
        if path.exists():
            return json.loads(path.read_text(encoding="utf-8"))

        url = base + "?" + urllib.parse.urlencode(params) if params else base
        for attempt in range(retries):
            wait = self.min_interval - (time.monotonic() - self._last)
            if wait > 0:
                time.sleep(wait)
            self._last = time.monotonic()
            self.live_requests += 1
            try:
                req = urllib.request.Request(url, headers={"User-Agent": self.user_agent, "Accept": "application/json"})
                with urllib.request.urlopen(req, timeout=30) as res:
                    data = json.loads(res.read().decode("utf-8"))
                path.write_text(json.dumps(data), encoding="utf-8")
                return data
            except urllib.error.HTTPError as e:
                if e.code == 404:
                    path.write_text("null", encoding="utf-8")   # remember misses too
                    return None
                if e.code in (429, 500, 502, 503, 504) and attempt < retries - 1:
                    time.sleep(2 ** (attempt + 2))
                    continue
                if e.code == 429:
                    raise QuotaExceeded(base) from e
                raise
            except (urllib.error.URLError, TimeoutError):
                if attempt < retries - 1:
                    time.sleep(2 ** (attempt + 1))
                    continue
                raise
        return None


class QuotaExceeded(RuntimeError):
    pass


# --------------------------------------------------------------------------- normalisation
_ARTICLES = re.compile(r"^(the|a|an)\s+")
_NON_WORD = re.compile(r"[^\w\s]")
_SPACES = re.compile(r"\s+")
_INITIALS = re.compile(r"\b(\w) (?=\w\b)")


def strip_accents(s: str) -> str:
    return "".join(c for c in unicodedata.normalize("NFKD", s) if not unicodedata.combining(c))


def normalize_title(title: str) -> str:
    """'The Hobbit: or, There and Back Again' -> 'hobbit or there and back again' (de-dup key)."""
    s = strip_accents(title).lower().replace("&", " and ")
    s = _SPACES.sub(" ", _NON_WORD.sub(" ", s)).strip()
    return _ARTICLES.sub("", s)


def normalize_author(name: str) -> str:
    """'J.R.R. Tolkien' and 'J. R. R. Tolkien' both -> 'jrr tolkien'."""
    s = strip_accents(name).lower()
    s = _SPACES.sub(" ", _NON_WORD.sub(" ", s)).strip()
    while True:  # collapse runs of single-letter initials
        collapsed = _INITIALS.sub(r"\1", s)
        if collapsed == s:
            return s
        s = collapsed


def display_author(name: str) -> str:
    """Tidy spacing in initials for display: 'J.R.R. Tolkien' -> 'J. R. R. Tolkien'."""
    s = re.sub(r"\.(?=[A-Za-z])", ". ", name.strip())
    return _SPACES.sub(" ", s)


_MD_LINK = re.compile(r"\[([^\]]+)\]\([^)]+\)")
_MD_REF = re.compile(r"\[([^\]]+)\]\[\d+\]")
_URL = re.compile(r"https?://\S+")
_TAG = re.compile(r"<[^>]+>")
_EMPHASIS = re.compile(r"\*{1,3}([^*\n]+?)\*{1,3}")


def clean_description(text: str | dict | None) -> str | None:
    """Strip markup, source notes and link lists from Open Library / Google descriptions."""
    if isinstance(text, dict):
        text = text.get("value")
    if not text:
        return None
    s = html.unescape(_TAG.sub(" ", text))
    # Open Library appends '----------' sections with "Also contained in", link lists, etc.
    s = re.split(r"\n\s*-{3,}|\n\s*\*{3,}|\n\s*Contains:|\n\s*Also contained in", s)[0]
    s = _MD_LINK.sub(r"\1", s)
    s = _MD_REF.sub(r"\1", s)
    s = re.sub(r"\(\s*\[?source\]?[^)]*\)", "", s, flags=re.I)
    s = _URL.sub("", s)
    s = _EMPHASIS.sub(r"\1", s)            # **bold** / *italic* / ***both***
    s = s.replace("*", " ").replace("__", " ")
    s = _SPACES.sub(" ", s).strip()
    return s or None


# --------------------------------------------------------------------------- ISBN
def _isbn10_ok(s: str) -> bool:
    if not re.fullmatch(r"\d{9}[\dX]", s):
        return False
    total = sum((10 - i) * (10 if c == "X" else int(c)) for i, c in enumerate(s))
    return total % 11 == 0


def _isbn13_ok(s: str) -> bool:
    if not re.fullmatch(r"\d{13}", s):
        return False
    total = sum(int(c) * (1 if i % 2 == 0 else 3) for i, c in enumerate(s))
    return total % 10 == 0


def clean_isbn(raw: str) -> str | None:
    s = re.sub(r"[^0-9Xx]", "", raw or "").upper()
    if len(s) == 10 and _isbn10_ok(s):
        return s
    if len(s) == 13 and _isbn13_ok(s):
        return s
    return None


def isbn10_to_13(isbn10: str) -> str:
    core = "978" + isbn10[:9]
    check = (10 - sum(int(c) * (1 if i % 2 == 0 else 3) for i, c in enumerate(core)) % 10) % 10
    return core + str(check)


def isbn13_to_10(isbn13: str) -> str | None:
    if not isbn13.startswith("978"):
        return None
    core = isbn13[3:12]
    check = (11 - sum((10 - i) * int(c) for i, c in enumerate(core)) % 11) % 11
    return core + ("X" if check == 10 else str(check))


def pick_isbns(candidates: list[str]) -> tuple[str | None, str | None]:
    """Prefer English-language-group ISBNs (978-0 / 978-1), which match the English editions we describe."""
    thirteen: list[str] = []
    for raw in candidates or []:
        s = clean_isbn(raw)
        if not s:
            continue
        thirteen.append(s if len(s) == 13 else isbn10_to_13(s))
    if not thirteen:
        return None, None
    english = [s for s in thirteen if s.startswith(("9780", "9781"))]
    best = (english or thirteen)[0]
    return isbn13_to_10(best), best

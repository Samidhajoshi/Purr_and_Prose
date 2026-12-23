# Purr & Prose 🐈📚

*Find your next chapter, one purr at a time.*

Purr & Prose is a personalised book recommendation platform with a hybrid recommender, reading-level classification and a cat librarian called Purrcival. See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the system design, data flows and database schema.

| Part | Stack | Folder |
|---|---|---|
| Web app | React 19, Vite, Tailwind CSS 4, React Router, Axios, Recharts, Lucide | `frontend/` |
| API | Java 17+, Spring Boot 3.5, Spring Security (JWT), Spring Data JPA, Flyway | `backend/` |
| Database | MySQL 8 | `backend/src/main/resources/db/migration/` |
| ML | Python 3.11+, FastAPI, scikit-learn, pandas, NumPy | `ml-service/` |

## Build status by phase

| Phase | Scope | Status |
|---|---|---|
| 1. Foundation | Structure, schema, auth (register/login/JWT), profile, design system, mascot | **Done** |
| 2. Core | Catalogue ingestion, search and filters, onboarding, preferences, library | **Done** |
| 3. Intelligence | Readability classifier, TF-IDF + co-reading similarity, hybrid ranker, explanations, offline evaluation ([docs/EVALUATION.md](docs/EVALUATION.md)) | **Done** |
| 4. Dashboard | Goal meter, Because you read…, popular in your genres, trending, hidden gems, reading stats page | **Done** |
| 5. Quality | Hardening, security review, responsive/accessibility pass, deployment | Next |

## Prerequisites

- JDK 17 or newer, and Maven 3.9+
- Node.js 20+
- Python 3.11+
- MySQL 8.0.16+ (CHECK constraints are enforced from 8.0.16), or Docker for `docker-compose.yml`

## 1. Database setup

As a MySQL admin user:

```sql
CREATE DATABASE purr_prose CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'purr'@'localhost' IDENTIFIED BY '<choose-a-password>';
GRANT ALL PRIVILEGES ON purr_prose.* TO 'purr'@'localhost';
```

You do not run any schema SQL by hand. Flyway applies `V1__init_schema.sql` when the backend first starts, and Hibernate then validates that the entities match the schema.

## 2. Environment configuration

Copy the relevant blocks of [.env.example](.env.example) into `backend/.env` and `ml-service/.env`. Every `.env` file is git-ignored. At minimum the backend needs `DB_PASSWORD` and `JWT_SECRET`:

```bash
python -c "import os,base64;print(base64.b64encode(os.urandom(48)).decode())"   # -> JWT_SECRET
```

The backend refuses to start without a JWT secret of at least 32 bytes.

## 3. Load the book catalogue

The seed catalogue (`database/seed/catalogue.json`, about 1,000 books) is already in the repo, so this step needs no API keys:

```bash
# 1. start the backend once (section 4) so Flyway creates the tables, then:
pip install -r ingestion/requirements.txt
python ingestion/load_catalogue.py          # reads DB_URL / DB_USERNAME / DB_PASSWORD from backend/.env
```

The loader is idempotent: re-running it updates books instead of duplicating them.

**Rebuilding the catalogue from the APIs (optional).** This needs `GOOGLE_BOOKS_API_KEY` in the root `.env`:

```bash
python ingestion/fetch_catalogue.py --per-genre 60     # ~15 min the first time; cached afterwards
```

Open Library is the primary source, because its metadata is CC0 and includes ratings and reading-log popularity. Google Books is called only when Open Library lacks a usable description or page count. All responses are cached in `ingestion/cache/` (git-ignored), so re-runs spend no quota. Each book records `description_source`. Google's terms restrict redistributing their content, so if this repository is public, consider dropping the few Google-sourced descriptions before publishing.

## 3b. Build the recommendation and classification data (ML service)

The ML service works without these steps, but with less to go on. Without the co-reading file, the history
signal falls back to learned genre and author interests only. Without the texts, every book is classified
from its description at low confidence.

```bash
cd ml-service
# 1. Download goodbooks-10k (CC BY-SA 4.0) and the Project Gutenberg catalogue into data/raw/ (git-ignored)
mkdir -p data/raw
curl -L -o data/raw/ratings.csv https://raw.githubusercontent.com/zygmuntz/goodbooks-10k/master/ratings.csv
curl -L -o data/raw/books.csv   https://raw.githubusercontent.com/zygmuntz/goodbooks-10k/master/books.csv
curl -L -o data/raw/pg_catalog.csv https://www.gutenberg.org/cache/epub/feeds/pg_catalog.csv
# 2. Map readers to the catalogue and build the co-reading neighbours
python -m evaluation.prepare_histories
python -m scripts.build_coread                 # -> artifacts/coread_neighbours.csv
# 3. Public-domain full texts for the classifier (official mirror, 2 s between requests: about 40 minutes)
python -m evaluation.gutenberg_texts
# 4. Offline evaluation (optional)
python -m evaluation.evaluate_recommender      # about 1 minute
python -m evaluation.evaluate_classifier       # needs human labels; see evaluation/labels/README.md
```

Then, as an admin, classify the catalogue: `POST /api/admin/books/classify-all?onlyUnclassified=false`.

ML service settings go in `ml-service/.env`:
- `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`: use a SELECT-only user if you can.
- `ML_SERVICE_API_KEY`: must match the backend's value.
- `WEIGHT_CONTENT`, `WEIGHT_PREFERENCE`, `WEIGHT_HISTORY`, `WEIGHT_LEVEL`: optional.

## 4. Run

```bash
# backend  (http://localhost:8080)
cd backend
mvn spring-boot:run

# ML service  (http://localhost:8000)
cd ml-service
python -m venv .venv
.venv\Scripts\activate          # macOS/Linux: source .venv/bin/activate
pip install -r requirements.txt
uvicorn app.main:app --reload --port 8000

# frontend  (http://localhost:5173, proxies /api to :8080)
cd frontend
npm install
npm run dev
```

## 5. Tests

```bash
cd backend && mvn test             # auth, search, library, onboarding, recommendations, classification (H2, ML mocked)
cd ml-service && pytest            # features, classifier, similarity, hybrid ranking, metrics, API contract
cd ingestion && pytest             # ISBN / title / author normalisation
cd frontend && npm run build       # production build check
```

**Verifying the schema on real MySQL.** The integration tests use H2 for speed, so they do not exercise the MySQL-specific migration (CHECK constraints, FULLTEXT indexes and so on). Start the backend once against MySQL and confirm that the log shows `Successfully applied 1 migration` followed by `Started PurrProseApplication`.

## API

All responses share one envelope: `{ "success": true, "data": ... }` or `{ "success": false, "error": { "code", "message", "fieldErrors" } }`.

| Method | Path | Auth | Purpose |
|---|---|---|---|
| POST | `/api/auth/register` | public | Create an account (and an empty preference profile). Returns a JWT. |
| POST | `/api/auth/login` | public | Exchange email and password for a JWT. |
| GET | `/api/users/me` | user | Current profile. |
| PATCH | `/api/users/me` | user | Update the display name. |
| PUT | `/api/users/me/password` | user | Change the password (requires the current one). |
| GET | `/api/books` | user | Browse with filters: `genre` (repeatable), `authorId`, `level`, `yearFrom`, `yearTo`, `minRating`, `length` (SHORT/MEDIUM/LONG), `readStatus` (READ/UNREAD), `sort` (POPULARITY/RATING/NEWEST/TITLE), `page`, `size` ≤ 50. |
| GET | `/api/books/search?q=` | user | Title / author / ISBN search (`searchIn`=ALL/TITLE/AUTHOR/ISBN), relevance-ranked, with the same filters. |
| GET | `/api/books/{id}` | user | Details, your shelf entry, more by the same author(s). |
| GET | `/api/genres` · `/api/authors?q=` | user | Genre list · author autocomplete. |
| GET/PUT | `/api/preferences` | user | Reading level, length, goals, favourite genres and authors (PUT replaces). |
| POST | `/api/onboarding` | user | Preferences plus books already read, in one transaction. |
| GET | `/api/library?status=&page=` | user | Your shelf entries and per-shelf counts. |
| POST | `/api/library` | user | Add a book to a shelf (409 if it is already on one). |
| PUT/DELETE | `/api/library/{id}` | user | Update status, rating, progress, dates, notes · remove. |
| GET | `/api/recommendations?limit=&includeRead=` | user | Hybrid-ranked feed with per-signal scores and reasons. Read books are left out unless `includeRead=true`. |
| GET | `/api/recommendations/similar/{bookId}` | user | Similar books by other authors (content + co-reading), with reasons. |
| GET | `/api/recommendations/explain/{bookId}` | user | Why this book would suit you (the explanation on the details page). |
| GET | `/api/recommendations/because-you-read?limit=` | user | Books similar to one you recently loved (else finished, else are reading); your shelves are excluded. `seed` is null when there is no suitable book. |
| GET | `/api/discover/trending?limit=` | user | Books other readers shelved most in the last 30 days (`source=COMMUNITY`); with too little activity, catalogue popularity (`source=CATALOGUE`). |
| GET | `/api/discover/favourite-genres?limit=` | user | Most popular books in your favourite genres (`note=NO_FAVOURITE_GENRES` if none are set). |
| GET | `/api/discover/hidden-gems?limit=` | user | Bayesian-average rating ≥ 10 ratings, bottom 40% of popularity, one per author, your genres first. |
| GET | `/api/analytics/overview` | user | Shelf counts, yearly goal and pace, pages read, average rating given, milestones. |
| GET | `/api/analytics/genres` | user | Genre, author and reading-level mix of the books you have read. |
| GET | `/api/analytics/reading-activity?months=` | user | Books finished and started per month (1–36 months); undated reads are counted separately. |
| POST | `/api/admin/books/{id}/classify` | admin | `{"level":"MEDIUM"}` sets a manual level; an empty body runs the classifier. Manual always wins. |
| DELETE | `/api/admin/books/{id}/manual-level` | admin | Remove the manual level; the latest automatic prediction applies again. |
| GET | `/api/admin/books/{id}/level-history` | admin | All predictions and overrides, with features and model version. |
| POST | `/api/admin/books/classify-all?onlyUnclassified=` | admin | Classify the catalogue. |
| GET | `/actuator/health` | public | Liveness. |

`/api/admin/**` requires the `ADMIN` role. To promote a user during development:
`UPDATE users SET role='ADMIN' WHERE email='you@example.com';`

## Data sources and terms

Book metadata comes from [Open Library](https://openlibrary.org/developers/api) and the [Google Books API](https://developers.google.com/books). Ingestion caches responses, throttles its requests, and stores metadata and cover URLs only, not book content.

- **The committed seed catalogue** (`database/seed/catalogue.json`) contains no Google Books content: the 68 descriptions that came from Google were removed before publishing, because Google's terms restrict redistribution. Re-running `fetch_catalogue.py` with your own API key restores them locally.
- **Reading histories** for co-reading similarity and evaluation come from [goodbooks-10k](https://github.com/zygmuntz/goodbooks-10k) (Zajac, 2017), licensed **CC BY-SA 4.0**. The derived `artifacts/coread_neighbours.csv` carries the same licence and attribution. Neither file is committed.
- **Full texts** for reading-level classification are public-domain books from [Project Gutenberg](https://www.gutenberg.org), fetched from its official mirror under its [robot access policy](https://www.gutenberg.org/policy/robot_access.html). They are not committed.

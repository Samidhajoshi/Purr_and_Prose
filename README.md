# Purr & Prose 🐈📚

*Find your next chapter, one purr at a time.*
<img width="1917" height="947" alt="image" src="https://github.com/user-attachments/assets/077d8e44-601c-46dd-aa04-5d377197562a" />

## 1. About the project

Purr & Prose is a personalised book recommendation web app. Purrcival, a cat librarian, guides each reader through it. It is built as a learning project to explore how a recommender can be personal, explainable and honestly evaluated.

What a reader can do:

- **Sign up and get onboarded.** Pick a reading level (Beginner, Medium or Advanced), favourite genres and authors, books already read, a preferred book length and a yearly reading goal. All of these can be changed later.
- **Get recommendations with reasons.** Every recommended book says *why*, for example "Recommended because you enjoyed *The Hobbit*", based on the signals that actually ranked it.
- **Browse the home dashboard.** Recommended for you, Because you read…, Continue reading, Popular in your genres, Trending, Hidden gems and reading-goal progress.
  <img width="1917" height="1022" alt="image" src="https://github.com/user-attachments/assets/10fce187-266c-43db-8ffb-83d3cd9e6002" />

- **Search the catalogue.** About 1,000 books, searchable by title, author or ISBN, with filters for genre, reading level, year, rating, length and read status.
  <img width="1916" height="1037" alt="image" src="https://github.com/user-attachments/assets/d553c8f7-481a-4de8-a73c-c7728f241f92" />

- **Keep a library.** Four shelves (Want to Read, Currently Reading, Read, Dropped), with ratings, private notes, progress and dates.
- **See reading stats.** Books per month, favourite genres and authors, reading-level mix, goal pace and milestones, all from the reader's own activity.
- **See a reading level for every book.** Levels are estimated automatically from the book's text, with an honest confidence score. A librarian (admin) can set a level by hand, and a manual level always wins.

The system design, data flows and database schema are in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). The full evaluation is in [docs/EVALUATION.md](docs/EVALUATION.md).

## 2. Tech stack

| Part | Technology | Folder |
|---|---|---|
| Web app | React 19, Vite, Tailwind CSS 4, React Router, Axios, Recharts, Lucide icons | `frontend/` |
| API | Java 17+, Spring Boot 3.5, Spring Security with JWT, Spring Data JPA, Flyway | `backend/` |
| Database | MySQL 8 | `backend/src/main/resources/db/migration/` |
| Recommendations and reading levels | Python 3.11+, FastAPI, scikit-learn, pandas, NumPy | `ml-service/` |
| Catalogue import | Python scripts using the Open Library and Google Books APIs | `ingestion/` |

How the parts talk to each other:

```
React app  ──HTTP/JSON──>  Spring Boot API  ──SQL──>  MySQL
                                 │                      ▲
                                 └──HTTP (service key)──> FastAPI ML service (reads the catalogue)
```

The browser only ever talks to the Spring Boot API. The API owns users, libraries and security. It calls the ML service for rankings, similar books, explanations and reading levels.

## 3. How recommendations work

### The hybrid score

For each book a reader hasn't shelved, the ML service computes four signals. Each one is scaled to 0–1 across the candidate books, then they are combined with configurable weights:

| Signal | Default weight | What it measures |
|---|---|---|
| **Content similarity** | 30% | TF-IDF vectors of each book's description, genres and authors, compared with cosine similarity. A book scores high if it is close to a few books the reader liked. Books similar to dropped or low-rated ones are pushed down. |
| **Preferences** | 25% | Matches with the reader's favourite genres, favourite authors and preferred length, taken from onboarding. |
| **Reading history** | 35% | "Readers who loved X also loved Y": co-reading neighbours learned from real reading data, plus genre and author interests learned from the reader's own shelves and ratings. |
| **Reading-level fit** | 10% | Same level scores highest, one step up is a stretch, one step down is lower, two apart is lowest. Books with an uncertain level count as neutral. |

How shelves and ratings count:

- **Read books** count by their rating (a 5★ book counts strongly, a 1★ book counts against).
- **Currently reading and Want to Read** count as mild interest.
- **Dropped books** count as a dislike.

Before ranking, hard rules remove books:

- **Shelved books are left out.** Books already Read, Dropped, Currently Reading or on Want to Read never appear. Read books can be included on request.
- **Strict level filtering** (optional) also removes books whose level is clearly wrong for the reader, but only books whose level is confidently known.

After ranking, a diversity rule keeps at most **2 books per author** in a feed.

**Explanations.** The top reasons shown on each book come from the signals that contributed most to its score, for example:

- *"Recommended because you enjoyed The Name of the Wind."*
- *"Readers who loved Dune also loved this."*
- *"You frequently read fantasy books."*
- *"A great next step up from your medium reading level."*

A reason is only shown when its signal actually contributed.

**New readers.** With no shelves yet, preferences and reading level drive the ranking, and a small popularity tie-break orders books that score equally.

**Other rows on the dashboard:**
- **Because you read…:** books similar to one the reader recently loved.
- **Trending:** what other readers shelved most in the last 30 days, with catalogue popularity as a fallback.
- **Hidden gems:** well-rated but little-known books, using a Bayesian average so a book with two 5★ ratings doesn't win.

### How reading levels are estimated

- **Text used:** the book's own words, not its blurb. For 143 public-domain books, six samples of about 800 words are taken from the full text (Project Gutenberg).
- **Measurements:** sentence length, word length, syllables, long-word share, vocabulary variety, Flesch Reading Ease and Flesch–Kincaid grade.
- **Bands:** Flesch ≥ 70 → Beginner, 50–69 → Medium, below 50 → Advanced.
- **Confidence:** lowered when there is only a description, little text, a score near a band edge, disagreement between samples, or verse or drama. Levels below 0.5 confidence are shown as "tentative".
- **Manual levels:** a level set by an admin always overrides the automatic one. Every prediction is stored with its method, confidence and model version.

### Test results

**Recommender, offline evaluation.**
- **Readers:** 1,972 real readers from the goodbooks-10k dataset. A separate group of 990 readers was used for tuning only.
- **Method:** a random 20% of each reader's ratings is hidden; a hidden book counts as relevant if it was rated 4★ or 5★.
- **Uncertainty:** the 95% confidence intervals are in [docs/EVALUATION.md](docs/EVALUATION.md).

| Method | Precision@10 | Recall@10 | NDCG@10 | Catalogue coverage |
|---|---|---|---|---|
| Most popular (baseline) | 0.084 | 0.147 | 0.139 | 5.0% |
| Genre match (baseline) | 0.088 | 0.159 | 0.153 | 25.9% |
| Content only (TF-IDF) | 0.105 | 0.202 | 0.209 | 93.8% |
| History only | 0.153 | 0.291 | 0.284 | 54.2% |
| **Hybrid, default weights** (30/25/35/10) | **0.138** | **0.262** | **0.262** | **79.8%** |
| Hybrid, weights tuned on the tuning group (30/0/60/10) | 0.157 | 0.299 | 0.290 | 65.1% |

- **Better than the baselines.** The hybrid beats genre matching by +0.109 NDCG@10 (95% CI +0.099 to +0.119), roughly 70% better, and covers far more of the catalogue.
- **History does most of the work.** Removing it drops NDCG@10 from 0.262 to 0.198.
- **Tuned weights aren't used yet.** Tuning set the preference weight to 0 because the simulated onboarding answers repeat the history data. Onboarding matters most for brand-new readers, a case this offline test cannot measure, so the app keeps the default weights.
- **The reading-level signal isn't tested here**, because the dataset's readers have no reading level.

**Reading-level classifier, against human labels.**
- **Labels:** 50 books, each labelled independently by two people. The two agreed 69% of the time (quadratic kappa 0.70), a realistic ceiling for any classifier.

| Method | Books | Accuracy | 95% CI |
|---|---|---|---|
| Flesch bands on full text | 40 | **65%** | 50–80% |
| Flesch bands on description only | 9 | 22% | 0–56% |
| Logistic regression, 7 features (leave-one-out) | 40 | 70% | 57–82% |

- **Descriptions aren't enough.** Levels from descriptions alone are close to chance, which is why they are capped at low confidence.
- **Most common error:** Medium books predicted as Beginner (9 of 16), because Flesch can't see vocabulary or style.
- **More labels needed.** About 100 labelled books would show whether the 7-feature model is really better than the simple bands.

**Automated tests.**

| Part | Tests | Covers |
|---|---|---|
| Backend | 79 passing | Authentication, login rate limiting, session revocation, search, library rules, onboarding, recommendations, discovery, analytics, classification |
| ML service | 42 passing | Feature extraction, classifier, similarity, hybrid ranking, metrics, API contract |
| Catalogue import | 8 passing | ISBN, title, author and description cleanup |

## 4. How to run the project

### Prerequisites
- JDK 17+ and Maven 3.9+
- Node.js 20+
- Python 3.11+
- MySQL 8.0.16+ (or Docker, using the included `docker-compose.yml`)

### Step 1: create the database

As a MySQL admin user:

```sql
CREATE DATABASE purr_prose CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'purr'@'localhost' IDENTIFIED BY '<choose-a-password>';
GRANT ALL PRIVILEGES ON purr_prose.* TO 'purr'@'localhost';
```

Or start a disposable MySQL with Docker: set `DB_PASSWORD` and `MYSQL_ROOT_PASSWORD` in the root `.env`, then run `docker compose up -d`.

You don't run any schema SQL by hand: Flyway creates and upgrades the tables when the backend starts.

### Step 2: set up environment files

Copy the matching blocks from [.env.example](.env.example) into `backend/.env` and `ml-service/.env`. All `.env` files are git-ignored. Never commit real values.

- **Backend:** needs at least `DB_PASSWORD` and `JWT_SECRET`. Generate the secret with:
  ```bash
  python -c "import os,base64;print(base64.b64encode(os.urandom(48)).decode())"
  ```
- **ML service:** needs the database settings and the same `ML_SERVICE_API_KEY` as the backend.

Optional settings:
- **Recommendation weights:** `WEIGHT_CONTENT`, `WEIGHT_PREFERENCE`, `WEIGHT_HISTORY` and `WEIGHT_LEVEL`.
- **Login and sign-up limits:** the `AUTH_*` variables.

### Step 3: start the three services

```bash
# Backend: http://localhost:8080
cd backend
mvn spring-boot:run

# ML service: http://localhost:8000
cd ml-service
python -m venv .venv
.venv\Scripts\activate            # macOS/Linux: source .venv/bin/activate
pip install -r requirements.txt
uvicorn app.main:app --port 8000

# Frontend: http://localhost:5173 (forwards /api to the backend)
cd frontend
npm install
npm run dev
```

### Step 4: load the book catalogue

The seed catalogue (`database/seed/catalogue.json`, about 1,000 books) is in the repo, so no API keys are needed:

```bash
pip install -r ingestion/requirements.txt
python ingestion/load_catalogue.py      # uses the DB settings in backend/.env; safe to re-run
```

Then open http://localhost:5173, sign up and complete onboarding. To use the librarian tools, make your account an admin:
`UPDATE users SET role='ADMIN' WHERE email='you@example.com';`

### Optional: richer recommendations and reading levels

The app works without these steps. Without them, the history signal relies only on learned genre and author interests, and every book's level comes from its description, at low confidence.

```bash
cd ml-service
mkdir -p data/raw
curl -L -o data/raw/ratings.csv https://raw.githubusercontent.com/zygmuntz/goodbooks-10k/master/ratings.csv
curl -L -o data/raw/books.csv   https://raw.githubusercontent.com/zygmuntz/goodbooks-10k/master/books.csv
curl -L -o data/raw/pg_catalog.csv https://www.gutenberg.org/cache/epub/feeds/pg_catalog.csv
python -m evaluation.prepare_histories     # map readers to the catalogue
python -m scripts.build_coread             # co-reading neighbours
python -m evaluation.gutenberg_texts       # public-domain texts (~40 min, polite download rate)
python -m evaluation.evaluate_recommender  # reproduce the recommender results (~1 min)
python -m evaluation.evaluate_classifier   # reproduce the classifier results
```

Then, as an admin, reclassify the catalogue: `POST /api/admin/books/classify-all?onlyUnclassified=false`.

To rebuild the catalogue itself from the book APIs, put `GOOGLE_BOOKS_API_KEY` in the root `.env` and run `python ingestion/fetch_catalogue.py --per-genre 60`. Responses are cached in `ingestion/cache/`.

### Running the tests

```bash
cd backend && mvn test           # uses an in-memory database; the ML service is mocked
cd ml-service && pytest
cd ingestion && pytest
cd frontend && npm run build
```

The backend tests use H2 for speed. To check the real MySQL migrations, start the backend against MySQL and look for `Successfully applied … migration` followed by `Started PurrProseApplication` in the log.

The full list of API endpoints is in [docs/API.md](docs/API.md).

## 5. Data sources

| Data | Source | Licence / terms | In this repo? |
|---|---|---|---|
| Book metadata, covers, ratings, popularity | [Open Library](https://openlibrary.org/developers/api) | CC0 metadata | Yes, in `database/seed/catalogue.json` |
| Missing descriptions and page counts | [Google Books API](https://developers.google.com/books) | Google's terms restrict redistribution | **Descriptions: no.** The 68 Google descriptions were removed before publishing; `fetch_catalogue.py` with your own key restores them locally. Page counts (plain facts) are kept |
| Reading histories for co-reading similarity and evaluation | [goodbooks-10k](https://github.com/zygmuntz/goodbooks-10k) (Zajac, 2017) | CC BY-SA 4.0 | No: downloaded on demand. The derived `coread_neighbours.csv` carries the same licence |
| Full texts for reading-level estimation | [Project Gutenberg](https://www.gutenberg.org) public-domain books | Fetched from the official mirror under its [robot access policy](https://www.gutenberg.org/policy/robot_access.html) | No: downloaded on demand |
| Reading-level labels | 50 books labelled by the project team | Project data | Yes, `ml-service/evaluation/labels/reading_levels.csv` |

The catalogue import caches API responses, throttles its requests and stores only metadata and cover links, never book content.

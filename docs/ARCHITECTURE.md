# Purr & Prose — Architecture

*Find your next chapter, one purr at a time.*

## 1. System overview

```
┌──────────────────────┐   HTTPS / JSON + JWT   ┌──────────────────────────┐
│  frontend/           │ ─────────────────────▶ │  backend/ (Spring Boot)  │
│  React + Vite        │ ◀───────────────────── │  - auth, users, library  │
│  Tailwind, Recharts  │                        │  - catalogue & search    │
└──────────────────────┘                        │  - analytics             │
                                                │  - orchestrates ML calls │
                                                └─────┬───────────┬────────┘
                                          JPA / JDBC  │           │ internal HTTP (X-Service-Key)
                                                      ▼           ▼
                                          ┌──────────────┐  ┌──────────────────────────┐
                                          │  MySQL 8     │  │  ml-service/ (FastAPI)   │
                                          │  (Flyway)    │  │  - readability classifier│
                                          └──────────────┘  │  - TF-IDF similarity     │
                                                 ▲          │  - hybrid ranker         │
                                                 │          └──────────────────────────┘
                                   ┌─────────────┴────────────┐
                                   │  ingestion/ (Python CLI) │──▶ Open Library, Google Books
                                   │  builds the catalogue    │
                                   └──────────────────────────┘
```

**Who owns what (to avoid duplicating logic):**

| Concern | Owner | Why |
|---|---|---|
| Users, auth, JWT, authorisation | Spring Boot | Single security boundary; the browser never talks to Python. |
| Persistence and transactions | Spring Boot (the only writer at runtime) | One source of truth for constraints and business rules. |
| Hard recommendation constraints (exclude READ/DROPPED, strict level) | Spring Boot builds the candidate set | These are business rules tied to the user's library. |
| Scoring, ranking, explanations | ML service | Numeric work belongs in the NumPy/scikit-learn stack. |
| Reading-level classification | ML service computes; Spring Boot persists and applies manual overrides | Python has the NLP tooling; Java enforces "manual beats automatic". |
| Catalogue ingestion | `ingestion/` batch scripts | An offline job that is rerunnable and rate-limit aware, kept out of request paths. |

The ML service is **stateless with respect to users**. Spring Boot sends it a compact user profile and a candidate set on each request. The ML service keeps only a TF-IDF index of the catalogue, which it rebuilds from a read-only DB connection or an export at start-up and on `POST /index/rebuild`.

## 2. Folder structure

```
purr-and-prose/
├── README.md                # overview, results, setup (API list in docs/API.md)
├── .env.example                 # every variable used by any service
├── docker-compose.yml           # optional: MySQL for local dev
├── docs/
│   ├── ARCHITECTURE.md          # this file
│   └── API.md                   # (phase 2) endpoint reference
├── database/
│   └── seed/                    # (phase 2) generated catalogue CSV/SQL
├── backend/                     # Spring Boot 3.5, Java 17+
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/purrprose/
│       │   ├── PurrProseApplication.java
│       │   ├── config/          # SecurityConfig, CORS, typed properties
│       │   ├── security/        # JwtService, JwtAuthenticationFilter, UserPrincipal
│       │   ├── common/          # ApiResponse, PageResponse, errors, GlobalExceptionHandler
│       │   ├── auth/            # register / login
│       │   ├── user/            # User entity, profile
│       │   ├── preference/      # (phase 2) onboarding & preferences
│       │   ├── book/            # (phase 2) Book, Author, Genre, search specs
│       │   ├── library/         # (phase 2) UserBook
│       │   ├── classification/  # (phase 3) level predictions, admin override
│       │   ├── recommendation/  # (phase 3) candidate building + MlClient
│       │   ├── discovery/       # (phase 4) trending, popular in genres, hidden gems
│       │   └── analytics/       # (phase 4) reading stats and goal pace
│       ├── main/resources/
│       │   ├── application.yml
│       │   └── db/migration/    # Flyway: V1__init_schema.sql, ...
│       └── test/
├── ml-service/                  # FastAPI
│   ├── requirements.txt
│   ├── app/
│   │   ├── main.py              # endpoints
│   │   ├── config.py
│   │   ├── classifier.py        # (phase 3)
│   │   ├── feature_extractor.py # (phase 3)
│   │   ├── similarity.py        # (phase 3)
│   │   └── recommender.py       # (phase 3)
│   ├── evaluation/              # (phase 5) offline P@10, R@10, NDCG@10, coverage
│   └── tests/
├── ingestion/                   # (phase 2) Open Library / Google Books import
└── frontend/                    # React + Vite + Tailwind v4
    ├── package.json
    ├── vite.config.js
    └── src/
        ├── main.jsx, App.jsx
        ├── api/                 # axios client + one module per resource
        ├── context/             # AuthContext
        ├── components/
        │   ├── mascot/          # Whiskers the cat librarian (SVG, expressions)
        │   ├── ui/              # Button, Field, Toast, Loader, FloatingStars
        │   └── layout/          # AppLayout, Navbar, ProtectedRoute
        ├── pages/               # Landing, Login, Register, Dashboard, ...
        └── styles/index.css     # design tokens (palette, fonts)
```

## 3. Data flows

### 3.1 Authentication
1. `POST /api/auth/register` → validate → BCrypt-hash the password → insert `users` and an empty `user_preferences` row in one transaction → return `{token, user}`.
2. `POST /api/auth/login` → `AuthThrottle` check → `AuthenticationManager` checks the BCrypt hash → return an HMAC-SHA-signed JWT (HS384 with a 48-byte key) (`sub` = user id, `role`, `ver`, `exp`).
3. Each later request sends `Authorization: Bearer <jwt>`. `JwtAuthenticationFilter` verifies the signature, issuer and expiry, loads the user, and rejects the token if its `ver` differs from `users.token_version`. Admin routes need `ROLE_ADMIN`.

**Hardening (phase 5).**
- *Brute force.* `AuthThrottle` is an in-memory fixed-window limiter: 5 failed logins per account and address, 50 per address, 10 sign-ups per address, per 15 minutes. It answers 429 `TOO_MANY_ATTEMPTS`. A successful login clears the account's count. State lives in one JVM, so it resets on restart and is not shared between instances; a multi-instance deployment would need a shared store such as Redis. The client address is the TCP peer: `X-Forwarded-For` is ignored because any client can set it.
- *Session revocation.* Changing the password increments `users.token_version` (migration V2), which invalidates every token issued before, on every device, and returns a fresh token for the current tab. Logout is still client-side only: a copied token stays valid until it expires or the password changes.
- *Known, accepted:* sign-up reveals whether an email is registered (`EMAIL_TAKEN`); login does not.
4. The frontend keeps the token in `localStorage`. On a 401, the axios interceptor clears the session and redirects to `/login`.
   *Trade-off:* `localStorage` can be read by XSS, while an HttpOnly cookie cannot, but cookies need CSRF protection. Mitigations here: short token lifetime (default 24 h), a strict Content-Security-Policy in production, and no `dangerouslySetInnerHTML`. Moving to cookies later is a contained change in `api/client.js` and `SecurityConfig`.

### 3.2 Recommendations (phase 3)
```
React ──GET /api/recommendations?page=0──▶ Spring Boot
  Spring Boot:
    1. load preferences, favourite genres/authors, library (status, rating)
    2. build the candidate set in SQL, applying the hard constraints:
         NOT IN (READ)            unless includeRead=true
         NOT IN (DROPPED)         always
         reading_level compatible when strict_level_filter = true
    3. POST ml-service /recommend { profile, candidateIds, weights, k }
  ML service:
    4. content score     = max cosine(TF-IDF(book), TF-IDF(liked books))
    5. preference score  = genre/author overlap with explicit favourites
    6. history score     = similarity to a profile vector weighted by
                           rating (+), CURRENTLY_READING (+), DROPPED (−)
    7. level score       = 1 − |level(book) − level(user)| / 2
    8. min-max normalise each signal to [0,1] over the candidate set,
       weighted sum (default .30/.25/.35/.10), sort, keep top-k
    9. explanation = template built from the strongest contributing signal(s)
       ("Because you enjoyed The Hobbit", ...)
  Spring Boot:
   10. hydrate ids → BookCard DTOs, attach score breakdown + explanations
```
Cold start: with no history, the history weight is redistributed proportionally to the other signals. This is visible in the response (`weightsApplied`), so it never happens silently.

### 3.3 Reading-level classification (phase 3)
`POST /api/admin/books/{id}/classify` with no body means automatic classification. Spring Boot gathers the best available text, in this order: a public-domain extract (Project Gutenberg, Open Library), then a first-chapter sample, then the description. It sends the text to `ml-service /classify`. The response carries `{level, confidence, features, modelVersion}`. Short or description-only text is **capped at low confidence** (see §5). With body `{level}`, the request records a MANUAL prediction, which always wins.

## 4. Database schema

Defined in `backend/src/main/resources/db/migration/V1__init_schema.sql` and managed by Flyway (`ddl-auto=validate`, so Hibernate never changes the schema).

```
users 1───1 user_preferences
users 1───* user_preferred_genres *───1 genres
users 1───* user_preferred_authors *───1 authors
users 1───* user_books *───1 books
books *───* authors   (book_authors, ordered)
books *───* genres    (book_genres)
books 1───* book_level_predictions
```

Key decisions:
- **`book_authors`** is added: the spec says a book can have multiple authors, which needs a junction table.
- **Effective reading level is cached on `books`** (`reading_level`, `reading_level_source`). Filtering and search run on every catalogue query, so they need an indexed column rather than a subquery over the prediction history. `book_level_predictions` keeps the full, auditable history (method, confidence, model version, features). The application recomputes the cache whenever a prediction is added, and a MANUAL prediction takes precedence.
- **Normalised keys**, `authors.normalized_name` and `books.normalized_title`, support de-duplication during ingestion. ISBN-10 and ISBN-13 are each unique but nullable, because some older books have no ISBN.
- **`user_books` UNIQUE(user_id, book_id)** stops duplicate library entries at the database level, not just in code.
- **CHECK constraints** cover rating 1–5, progress 0–100, and finished ≥ started. MySQL enforces these from 8.0.16.
- **Search** ranks by a portable relevance score (exact title > title prefix > title words > author match) over normalised columns. At 500–1,000 books an indexed `LIKE` is fast enough, and MySQL FULLTEXT can be added in a later migration if the catalogue grows. ISBN search uses the unique indexes.
- All tables use InnoDB and utf8mb4. Timestamps are kept in UTC.

## 5. Known limitations to address honestly

1. **Readability from descriptions is weak.** Blurbs are marketing copy, not the book's prose. Flesch scores on 80 words are noisy. The classifier will report `text_source` and cap confidence, for example at ≤ 0.4 for description-only input. Calibration needs a human-labelled set, which phase 5 builds and documents.
2. **Synthetic users make evaluation circular.** If test histories are generated by "pick books from favourite genres", a genre-matching recommender will look excellent. Phase 5 evaluation will use a time/leave-out split, compare against popularity and genre-only baselines, and report that the users are synthetic.
3. **External API terms and limits.** Open Library asks bulk users to use data dumps or to identify themselves and throttle. Google Books needs an API key, which goes in `GOOGLE_BOOKS_API_KEY`, and has a daily quota. Ingestion runs offline, caches responses, and stores only metadata.

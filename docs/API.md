# API reference

All responses share one envelope: `{ "success": true, "data": ... }` or `{ "success": false, "error": { "code", "message", "fieldErrors" } }`.

| Method | Path | Auth | Purpose |
|---|---|---|---|
| POST | `/api/auth/register` | public | Create an account (and an empty preference profile). Returns a JWT. |
| POST | `/api/auth/login` | public | Exchange email and password for a JWT. Too many failed attempts return 429 `TOO_MANY_ATTEMPTS`. |
| GET | `/api/users/me` | user | Current profile. |
| PATCH | `/api/users/me` | user | Update the display name. |
| PUT | `/api/users/me/password` | user | Change the password (requires the current one). Signs out every other session and returns a fresh JWT. |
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

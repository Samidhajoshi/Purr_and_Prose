-- Purr & Prose — initial schema (MySQL 8.0.16+, InnoDB, utf8mb4)
-- Managed by Flyway. Never edit an applied migration: add V2__..., V3__... instead.

-- ---------------------------------------------------------------- users
CREATE TABLE users (
    id                    BIGINT        NOT NULL AUTO_INCREMENT,
    email                 VARCHAR(255)  NOT NULL,
    password_hash         VARCHAR(100)  NOT NULL,
    display_name          VARCHAR(80)   NOT NULL,
    role                  VARCHAR(20)   NOT NULL DEFAULT 'USER',
    onboarding_completed  BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at            TIMESTAMP(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at            TIMESTAMP(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT ck_users_role CHECK (role IN ('USER', 'ADMIN'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------- user_preferences (1:1 with users)
-- Keyed by user_id (shared primary key): the favourite-genre/author tables reference the same id.
CREATE TABLE user_preferences (
    user_id               BIGINT        NOT NULL,
    reading_level         VARCHAR(20)   NULL,
    preferred_length      VARCHAR(20)   NOT NULL DEFAULT 'ANY',
    yearly_goal_books     INT           NULL,
    reading_goal_note     VARCHAR(500)  NULL,
    strict_level_filter   BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at            TIMESTAMP(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at            TIMESTAMP(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_user_preferences PRIMARY KEY (user_id),
    CONSTRAINT fk_user_preferences_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_pref_level  CHECK (reading_level IS NULL OR reading_level IN ('BEGINNER', 'MEDIUM', 'ADVANCED')),
    CONSTRAINT ck_pref_length CHECK (preferred_length IN ('SHORT', 'MEDIUM', 'LONG', 'ANY')),
    CONSTRAINT ck_pref_goal   CHECK (yearly_goal_books IS NULL OR yearly_goal_books BETWEEN 1 AND 1000)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------- authors
CREATE TABLE authors (
    id                    BIGINT        NOT NULL AUTO_INCREMENT,
    name                  VARCHAR(255)  NOT NULL,
    normalized_name       VARCHAR(255)  NOT NULL,   -- lower-case, accents/punctuation stripped: de-dup key
    open_library_key      VARCHAR(40)   NULL,       -- e.g. OL26320A
    created_at            TIMESTAMP(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_authors PRIMARY KEY (id),
    CONSTRAINT uq_authors_normalized UNIQUE (normalized_name),
    CONSTRAINT uq_authors_ol_key UNIQUE (open_library_key),
    INDEX ix_authors_name (name(191))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------- genres
CREATE TABLE genres (
    id                    BIGINT        NOT NULL AUTO_INCREMENT,
    name                  VARCHAR(60)   NOT NULL,
    slug                  VARCHAR(60)   NOT NULL,
    CONSTRAINT pk_genres PRIMARY KEY (id),
    CONSTRAINT uq_genres_name UNIQUE (name),
    CONSTRAINT uq_genres_slug UNIQUE (slug)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------- books
CREATE TABLE books (
    id                         BIGINT        NOT NULL AUTO_INCREMENT,
    title                      VARCHAR(500)  NOT NULL,
    subtitle                   VARCHAR(500)  NULL,
    normalized_title           VARCHAR(500)  NOT NULL,   -- de-dup key together with first author
    description                TEXT          NULL,
    description_source         VARCHAR(20)   NULL,      -- OPEN_LIBRARY | GOOGLE_BOOKS (licensing / audit)
    isbn10                     VARCHAR(10)   NULL,
    isbn13                     VARCHAR(13)   NULL,
    publication_year           INT           NULL,
    publisher                  VARCHAR(255)  NULL,
    page_count                 INT           NULL,
    language_code              VARCHAR(10)   NULL,
    cover_url                  VARCHAR(1000) NULL,
    average_rating             DECIMAL(3,2)  NULL,
    ratings_count              INT           NOT NULL DEFAULT 0,
    popularity_score           DOUBLE        NOT NULL DEFAULT 0,   -- derived at ingestion; refreshed from library activity
    open_library_work_id       VARCHAR(40)   NULL,
    google_books_id            VARCHAR(40)   NULL,
    -- Cached *effective* reading level (manual override > latest automatic). History: book_level_predictions.
    reading_level              VARCHAR(20)   NULL,
    reading_level_source       VARCHAR(20)   NULL,
    reading_level_confidence   DECIMAL(4,3)  NULL,
    created_at                 TIMESTAMP(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at                 TIMESTAMP(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_books PRIMARY KEY (id),
    CONSTRAINT uq_books_isbn10 UNIQUE (isbn10),
    CONSTRAINT uq_books_isbn13 UNIQUE (isbn13),
    CONSTRAINT uq_books_ol_work UNIQUE (open_library_work_id),
    CONSTRAINT uq_books_gb_id UNIQUE (google_books_id),
    CONSTRAINT ck_books_rating  CHECK (average_rating IS NULL OR average_rating BETWEEN 0 AND 5),
    CONSTRAINT ck_books_pages   CHECK (page_count IS NULL OR page_count > 0),
    CONSTRAINT ck_books_level   CHECK (reading_level IS NULL OR reading_level IN ('BEGINNER', 'MEDIUM', 'ADVANCED')),
    CONSTRAINT ck_books_lsource CHECK (reading_level_source IS NULL OR reading_level_source IN ('AUTOMATIC', 'MANUAL')),
    INDEX ix_books_normalized_title (normalized_title(191)),
    INDEX ix_books_year (publication_year),
    INDEX ix_books_rating (average_rating),
    INDEX ix_books_popularity (popularity_score),
    INDEX ix_books_level (reading_level),
    INDEX ix_books_pages (page_count)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------- book_authors (M:N, ordered)
CREATE TABLE book_authors (
    book_id       BIGINT   NOT NULL,
    author_id     BIGINT   NOT NULL,
    author_order  INT      NOT NULL DEFAULT 0,
    CONSTRAINT pk_book_authors PRIMARY KEY (book_id, author_id),
    CONSTRAINT fk_book_authors_book   FOREIGN KEY (book_id)   REFERENCES books (id)   ON DELETE CASCADE,
    CONSTRAINT fk_book_authors_author FOREIGN KEY (author_id) REFERENCES authors (id) ON DELETE RESTRICT,
    INDEX ix_book_authors_author (author_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- ---------------------------------------------------------------- book_genres (M:N)
CREATE TABLE book_genres (
    book_id   BIGINT NOT NULL,
    genre_id  BIGINT NOT NULL,
    CONSTRAINT pk_book_genres PRIMARY KEY (book_id, genre_id),
    CONSTRAINT fk_book_genres_book  FOREIGN KEY (book_id)  REFERENCES books (id)  ON DELETE CASCADE,
    CONSTRAINT fk_book_genres_genre FOREIGN KEY (genre_id) REFERENCES genres (id) ON DELETE RESTRICT,
    INDEX ix_book_genres_genre (genre_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- ---------------------------------------------------------------- user_preferred_genres
CREATE TABLE user_preferred_genres (
    user_id     BIGINT       NOT NULL,
    genre_id    BIGINT       NOT NULL,
    created_at  TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_user_preferred_genres PRIMARY KEY (user_id, genre_id),
    CONSTRAINT fk_upg_user  FOREIGN KEY (user_id)  REFERENCES users (id)  ON DELETE CASCADE,
    CONSTRAINT fk_upg_genre FOREIGN KEY (genre_id) REFERENCES genres (id) ON DELETE CASCADE,
    INDEX ix_upg_genre (genre_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- ---------------------------------------------------------------- user_preferred_authors
CREATE TABLE user_preferred_authors (
    user_id     BIGINT       NOT NULL,
    author_id   BIGINT       NOT NULL,
    created_at  TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_user_preferred_authors PRIMARY KEY (user_id, author_id),
    CONSTRAINT fk_upa_user   FOREIGN KEY (user_id)   REFERENCES users (id)   ON DELETE CASCADE,
    CONSTRAINT fk_upa_author FOREIGN KEY (author_id) REFERENCES authors (id) ON DELETE CASCADE,
    INDEX ix_upa_author (author_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- ---------------------------------------------------------------- user_books (personal library)
CREATE TABLE user_books (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    user_id           BIGINT        NOT NULL,
    book_id           BIGINT        NOT NULL,
    status            VARCHAR(20)   NOT NULL,
    rating            INT           NULL,
    notes             TEXT          NULL,          -- private review / notes
    progress_percent  INT           NOT NULL DEFAULT 0,
    started_at        DATE          NULL,
    finished_at       DATE          NULL,
    from_onboarding   BOOLEAN       NOT NULL DEFAULT FALSE,   -- "books already read" entered at sign-up (no dates)
    created_at        TIMESTAMP(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at        TIMESTAMP(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_user_books PRIMARY KEY (id),
    CONSTRAINT uq_user_books_user_book UNIQUE (user_id, book_id),
    CONSTRAINT fk_user_books_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_user_books_book FOREIGN KEY (book_id) REFERENCES books (id) ON DELETE CASCADE,
    CONSTRAINT ck_user_books_status   CHECK (status IN ('WANT_TO_READ', 'CURRENTLY_READING', 'READ', 'DROPPED')),
    CONSTRAINT ck_user_books_rating   CHECK (rating IS NULL OR rating BETWEEN 1 AND 5),
    CONSTRAINT ck_user_books_progress CHECK (progress_percent BETWEEN 0 AND 100),
    CONSTRAINT ck_user_books_dates    CHECK (finished_at IS NULL OR started_at IS NULL OR finished_at >= started_at),
    INDEX ix_user_books_user_status (user_id, status),
    INDEX ix_user_books_finished (user_id, finished_at),
    INDEX ix_user_books_book (book_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------- book_level_predictions (audit history)
CREATE TABLE book_level_predictions (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    book_id           BIGINT        NOT NULL,
    predicted_level   VARCHAR(20)   NOT NULL,
    confidence        DECIMAL(4,3)  NOT NULL,
    method            VARCHAR(20)   NOT NULL,            -- AUTOMATIC | MANUAL
    model_version     VARCHAR(40)   NULL,                -- NULL for MANUAL
    text_source       VARCHAR(30)   NULL,                -- FULL_TEXT_EXTRACT | SAMPLE | DESCRIPTION
    sample_word_count INT           NULL,
    features_json     JSON          NULL,                -- flesch, fk_grade, avg sentence length, ...
    flesch_reading_ease DECIMAL(6,2) NULL,
    created_by        BIGINT        NULL,                -- admin who made a MANUAL override
    created_at        TIMESTAMP(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_book_level_predictions PRIMARY KEY (id),
    CONSTRAINT fk_blp_book FOREIGN KEY (book_id)    REFERENCES books (id) ON DELETE CASCADE,
    CONSTRAINT fk_blp_user FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT ck_blp_level  CHECK (predicted_level IN ('BEGINNER', 'MEDIUM', 'ADVANCED')),
    CONSTRAINT ck_blp_method CHECK (method IN ('AUTOMATIC', 'MANUAL')),
    CONSTRAINT ck_blp_conf   CHECK (confidence BETWEEN 0 AND 1),
    CONSTRAINT ck_blp_source CHECK (text_source IS NULL OR text_source IN ('FULL_TEXT_EXTRACT', 'SAMPLE', 'DESCRIPTION')),
    INDEX ix_blp_book_created (book_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- ---------------------------------------------------------------- reference data
INSERT INTO genres (name, slug) VALUES
    ('Fantasy', 'fantasy'),
    ('Romance', 'romance'),
    ('Mystery', 'mystery'),
    ('Thriller', 'thriller'),
    ('Science Fiction', 'science-fiction'),
    ('Historical Fiction', 'historical-fiction'),
    ('Horror', 'horror'),
    ('Self-help', 'self-help'),
    ('Philosophy', 'philosophy'),
    ('Classics', 'classics'),
    ('Young Adult', 'young-adult'),
    ('Biography', 'biography'),
    ('Adventure', 'adventure'),
    ('Other', 'other');

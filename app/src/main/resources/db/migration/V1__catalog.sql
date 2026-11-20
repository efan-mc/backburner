-- Shared film catalogue
CREATE TABLE films (
    tmdb_id integer PRIMARY KEY,
    title text NOT NULL,
    release_date date,
    runtime_minutes smallint,
    poster_path text,
    vote_average double precision NOT NULL DEFAULT 0,
    genres text[] NOT NULL DEFAULT '{}',
    keywords text[] NOT NULL DEFAULT '{}',
    directors text[] NOT NULL DEFAULT '{}',
    metadata_fetched_at timestamptz NOT NULL,
    rating_fetched_at timestamptz NOT NULL
);

-- Letterboxd stored search
CREATE TABLE title_matches (
    title text NOT NULL,
    year smallint NOT NULL,
    tmdb_id integer REFERENCES films,
    rule text NOT NULL CHECK ( rule IN ('EXACT', 'YEAR_OFF_BY_ONE', 'FAILED')),
    matched_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (title, year),
    CHECK ( (rule = 'FAILED') = (tmdb_id IS NULL) )
);

CREATE TABLE film_fetch_queue (
    title text NOT NULL,
    year smallint NOT NULL,
    enqueued_at timestamptz NOT NULL DEFAULT now(),
    attempts smallint NOT NULL DEFAULT 0,
    next_attempt_at timestamptz NOT NULL DEFAULT now(),
    last_error text,
    PRIMARY KEY (title, year)
);

CREATE INDEX film_fetch_queue_due ON film_fetch_queue (next_attempt_at);
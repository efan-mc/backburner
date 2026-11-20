-- Per-user data from uploaded file

CREATE TABLE members (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    created_at timestamptz NOT NULL DEFAULT now(),
    last_seen_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX members_last_seen ON members (last_seen_at);

-- One row per film of export
CREATE TABLE member_films (
    member_id uuid NOT NULL REFERENCES members ON DELETE CASCADE,
    title text NOT NULL,
    year smallint NOT NULL,
    on_watchlist boolean NOT NULL DEFAULT false,
    date_added date,
    rating numeric(2,1) CHECK ( rating BETWEEN 0.5 and 5.0 ),
    watched boolean NOT NULL DEFAULT false,
    PRIMARY KEY (member_id, title, year),
    CHECK ( on_watchlist = (date_added IS NOT NULL ) )
);

-- What the page shows beyond the score. Nullable: rows fetched before V4 fill in on their next fetch
ALTER TABLE films
    ADD COLUMN backdrop_path text,
    ADD COLUMN overview text,
    ADD COLUMN tagline text,
    ADD COLUMN top_cast text[] NOT NULL DEFAULT '{}';

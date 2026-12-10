-- FAILED because TMDB kept erroring, not because nothing matched. The daily run puts these back in the queue
ALTER TABLE title_matches
    ADD COLUMN errored boolean NOT NULL DEFAULT false,
    ADD CHECK ( NOT errored OR rule = 'FAILED' );

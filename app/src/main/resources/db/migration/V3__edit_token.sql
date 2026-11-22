-- Only the hash is stored. Default is a hash nobody has the token for,
-- so old rows and inserts without a hash are read only
ALTER TABLE members
    ADD COLUMN edit_token_hash bytea NOT NULL DEFAULT sha256(gen_random_uuid()::text::bytea);

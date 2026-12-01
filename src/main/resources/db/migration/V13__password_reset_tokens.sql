ALTER TABLE tokens
    ADD COLUMN reset_user_id bigint REFERENCES userses(id) ON DELETE CASCADE,
    ADD COLUMN reset_credential_version integer,
    ADD CONSTRAINT token_reset_account_check
        CHECK ((reset_user_id IS NULL) = (reset_credential_version IS NULL));

CREATE UNIQUE INDEX token_reset_hash_unique ON tokens (token_value) WHERE reset_user_id IS NOT NULL;
CREATE INDEX token_reset_user_idx ON tokens (reset_user_id) WHERE reset_user_id IS NOT NULL;

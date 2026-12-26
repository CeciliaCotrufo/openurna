#!/bin/sh
# Creates the append-only table of the bulletin board and the user of the application.
# PostgreSQL runs it only once, when the database is created.
set -e

psql -v ON_ERROR_STOP=1 -v app_password="$BULLETIN_APP_PASSWORD" \
     --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<'SQL'

CREATE TABLE entry (
    sequence         BIGINT PRIMARY KEY CHECK (sequence >= 0),
    type             TEXT NOT NULL,
    election_id      TEXT NOT NULL,
    previous_hash    TEXT NOT NULL UNIQUE,       -- the chain can never fork
    created_at       TIMESTAMPTZ(3) NOT NULL,
    payload          BYTEA NOT NULL,             -- exactly the bytes received
    payload_hash     TEXT NOT NULL,
    sender           TEXT NOT NULL,
    sender_signature TEXT NOT NULL,
    hash             TEXT NOT NULL UNIQUE,
    signature        TEXT NOT NULL,
    token_id         TEXT UNIQUE,                -- only for votes: one vote per token
    receipt_hash     TEXT,                       -- only for votes
    UNIQUE (type, payload_hash),                 -- the same request never creates two entries
    CHECK ((type = 'VOTE') = (token_id IS NOT NULL AND receipt_hash IS NOT NULL))
);

-- Only one CONFIG, SEAL and RESULT for each election, and one partial decryption for each node
CREATE UNIQUE INDEX entry_once_per_election ON entry (election_id, type)
    WHERE type IN ('CONFIG', 'SEAL', 'RESULT');
CREATE UNIQUE INDEX entry_once_per_scrutineer ON entry (election_id, sender)
    WHERE type = 'PARTIAL_DECRYPTION';

-- Append-only: not even the owner of the table can change or delete an entry
CREATE FUNCTION forbid_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'The bulletin board is append-only';
END;
$$;

CREATE TRIGGER entry_append_only BEFORE UPDATE OR DELETE ON entry
    FOR EACH ROW EXECUTE FUNCTION forbid_change();

CREATE TRIGGER entry_no_truncate BEFORE TRUNCATE ON entry
    FOR EACH STATEMENT EXECUTE FUNCTION forbid_change();

-- The application can only read and add entries
CREATE ROLE bulletin_app LOGIN PASSWORD :'app_password';
GRANT SELECT, INSERT ON entry TO bulletin_app;
SQL

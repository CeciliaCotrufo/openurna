-- The two ballot box replicas share this database and can start together:
-- the lock lets only one of them create the tables at a time
SELECT pg_advisory_lock(8082);

-- Copy of what the bulletin board says about each election
CREATE TABLE IF NOT EXISTS election (
                                        election_id TEXT PRIMARY KEY,
                                        config      TEXT  NOT NULL,
                                        token_key   BYTEA NOT NULL,
                                        election_key BYTEA,
                                        phase       TEXT  NOT NULL,
                                        sealed      BOOLEAN NOT NULL DEFAULT FALSE
);

-- Register of the used tokens: the primary key makes a second vote impossible,
-- also when the two replicas receive it at the same moment
CREATE TABLE IF NOT EXISTS spent_token (
                                           election_id  TEXT  NOT NULL REFERENCES election,
                                           token_value  BYTEA NOT NULL,
                                           receipt_hash TEXT  NOT NULL,
                                           PRIMARY KEY (election_id, token_value)
    );

-- Accepted ballots, in the JSON format of the VOTE entry. publish_at is a random time and
-- is deleted after the publication. A refused ballot is not sent again by itself.
-- No other date, address or progressive number: they would help to link a ballot to a
-- student (RNF1)
CREATE TABLE IF NOT EXISTS ballot (
                                      election_id     TEXT  NOT NULL,
                                      token_value     BYTEA NOT NULL,
                                      content         BYTEA NOT NULL,
                                      publish_at      TIMESTAMPTZ,
                                      refused         BOOLEAN NOT NULL DEFAULT FALSE,
                                      PRIMARY KEY (election_id, token_value),
    FOREIGN KEY (election_id, token_value) REFERENCES spent_token
    );

SELECT pg_advisory_unlock(8082);

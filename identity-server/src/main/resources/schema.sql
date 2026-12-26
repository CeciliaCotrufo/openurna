-- identity-db: who received a voting token. It never contains the token itself.

CREATE TABLE IF NOT EXISTS election_key (
                                            election_id           TEXT  NOT NULL UNIQUE,
                                            public_key            BYTEA NOT NULL,
                                            encrypted_private_key BYTEA NOT NULL,
                                            salt                  TEXT  NOT NULL
);

-- One token per student and election (RF4, RNF3).
-- No date, IP address or progressive number: they could be compared with the ballot box (RNF1).
CREATE TABLE IF NOT EXISTS issued_token (
                                            election_id     TEXT  NOT NULL REFERENCES election_key (election_id),
    student_id      TEXT  NOT NULL,
    blinded_message BYTEA NOT NULL,
    UNIQUE (election_id, student_id)
    );
package it.poliba.openurna.ballotbox.validation;

/**
 * Why a ballot is refused. The reason is written in the logs, so it never says
 * anything about the voter or the token.
 */
public enum RejectionReason {
    ELECTION_NOT_OPEN,
    INVALID_TOKEN,
    TOKEN_ALREADY_USED,
    MALFORMED_BALLOT
}

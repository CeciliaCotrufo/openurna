package it.poliba.openurna.identity;

/**
 * Voter data read from the university login, independent of the protocol used (OIDC or SAML).
 * It is the common format of the Adapter pattern (RF3, RNF3) and only carries data:
 * the right to vote is checked by EligibilityService.
 */
public record VoterAttributes(
        String studentId,
        String enrollmentStatus,
        String department
) {
}
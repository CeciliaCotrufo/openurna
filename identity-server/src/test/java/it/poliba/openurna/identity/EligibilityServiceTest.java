package it.poliba.openurna.identity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;

class EligibilityServiceTest {

    private static final Authentication SESSION = new TestingAuthenticationToken("student", null);

    private static boolean isEligible(String enrollmentStatus, String department) {
        IdentityProvider fakeAdapter =
                session -> new VoterAttributes("100001", enrollmentStatus, department);
        return new EligibilityService(fakeAdapter, () -> Set.of("DEI")).isEligible(SESSION);
    }

    @Test
    void activeStudentOfTheDepartmentCanVote() {
        assertTrue(isEligible("active", "DEI"));
    }

    @Test
    void inactiveStudentCannotVote() {
        assertFalse(isEligible("inactive", "DEI"));
    }

    @Test
    void studentOfAnotherDepartmentCannotVote() {
        assertFalse(isEligible("active", "DMMM"));
    }

    @Test
    void unknownEnrollmentStatusCannotVote() {
        assertFalse(isEligible("suspended", "DEI"));
    }
}
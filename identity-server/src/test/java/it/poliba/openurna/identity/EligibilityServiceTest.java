package it.poliba.openurna.identity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
        ElectorateCriteria criteria = new ElectorateCriteria(Set.of("DEI"));
        return new EligibilityService(fakeAdapter, criteria).isEligible(SESSION);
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

    @Test
    void criteriaWithoutDepartmentsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new ElectorateCriteria(Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new ElectorateCriteria(null));
    }
}
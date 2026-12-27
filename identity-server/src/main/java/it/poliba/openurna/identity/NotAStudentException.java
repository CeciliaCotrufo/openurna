package it.poliba.openurna.identity;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * The login is valid, but the account has no student number: for example, a member of the
 * electoral commission. The voting app offers to leave the session and use another account.
 */
@ResponseStatus(HttpStatus.FORBIDDEN)
public class NotAStudentException extends RuntimeException {

    public NotAStudentException() {
        super("The account does not belong to a student");
    }
}

package it.poliba.openurna.scrutineer;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;

import javax.security.auth.x500.X500Principal;
import java.security.cert.X509Certificate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CallersTest {

    private final Callers callers = new Callers("/certs");

    private static MockHttpServletRequest requestFrom(String subject) {
        X509Certificate certificate = mock(X509Certificate.class);
        when(certificate.getSubjectX500Principal()).thenReturn(new X500Principal(subject));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("jakarta.servlet.request.X509Certificate", new X509Certificate[] {certificate});
        return request;
    }

    @Test
    void theExpectedComponentIsAccepted() {
        assertDoesNotThrow(() -> callers.require(requestFrom("CN=bulletin-board"), "bulletin-board"));
    }

    @Test
    void anybodyElseIsRefused() {
        assertThrows(ResponseStatusException.class,
                () -> callers.require(requestFrom("CN=scrutineer-2"), "scrutineer-1"));
        assertThrows(ResponseStatusException.class,
                () -> callers.require(requestFrom("CN=bulletin-board, O=Other"), "bulletin-board"));
        assertThrows(ResponseStatusException.class,
                () -> callers.require(new MockHttpServletRequest(), "bulletin-board"));
    }

    @Test
    void withoutCertificatesNothingIsChecked() {
        assertDoesNotThrow(() -> new Callers("").require(new MockHttpServletRequest(), "bulletin-board"));
    }
}

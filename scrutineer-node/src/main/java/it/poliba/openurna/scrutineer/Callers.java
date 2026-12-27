package it.poliba.openurna.scrutineer;

import it.poliba.openurna.core.bulletin.client.ComponentCertificates;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.security.GeneralSecurityException;
import java.security.cert.X509Certificate;

/**
 * Checks which component sent a request, from its TLS certificate (mTLS). The server already
 * accepted only certificates of our authority; here we check that it is the expected component.
 */
@Component
public class Callers {

    /** Where the server puts the certificate of the caller. */
    private static final String CLIENT_CERTIFICATES = "jakarta.servlet.request.X509Certificate";

    private final boolean enabled;

    /** @param certificatesFolder empty only in the local tests, where there is no TLS */
    public Callers(@Value("${openurna.board.certificates}") String certificatesFolder) {
        this.enabled = !certificatesFolder.isBlank();
    }

    /**
     * @param component for example {@code commission-panel}
     * @throws ResponseStatusException 403 if the request comes from anybody else
     */
    public void require(HttpServletRequest request, String component) {
        if (enabled && !component.equals(nameOf(request))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only " + component + " can do this");
        }
    }

    private static String nameOf(HttpServletRequest request) {
        X509Certificate[] client = (X509Certificate[]) request.getAttribute(CLIENT_CERTIFICATES);
        try {
            return client == null ? null : ComponentCertificates.componentName(client[0]);
        } catch (GeneralSecurityException e) {
            return null;
        }
    }
}

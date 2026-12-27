package it.poliba.openurna.commission.nodes;

import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.bulletin.payload.DkgPublicPayload;
import it.poliba.openurna.core.bulletin.payload.ScrutineerKey;
import it.poliba.openurna.core.bulletin.payload.SealHashPayload;
import tools.jackson.core.JacksonException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.GeneralSecurityException;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.Optional;

/**
 * Client of the REST API of one scrutineer node. The panel reads only public data: the
 * share of the private key never leaves the node (RNF1).
 */
public class ScrutineerNode {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private record DkgRequest(String electionId, int threshold, String attemptId) {
    }

    private record DkgAnswer(DkgStatus status) {
    }

    private record DecryptionAnswer(DecryptionStatus status) {
    }

    /** Public data read from a node, with the certificate of the key that signed them. */
    record SignedKey(DkgPublicPayload payload, String certificate) {

        ScrutineerKey toScrutineerKey() {
            return new ScrutineerKey(payload.scrutineerIndex(), payload.verificationKey(), payload.commitments(),
                    certificate);
        }
    }

    private final int index;
    private final String address;
    private final HttpClient http;
    private final X509Certificate authority;

    /**
     * @param index     number of the scrutineer, from 1
     * @param address   for example {@code https://scrutineer-1:8084}
     * @param authority issuer of the certificates; null to skip the signatures, only for local tests
     */
    ScrutineerNode(int index, String address, HttpClient http, X509Certificate authority) {
        this.index = index;
        this.address = address;
        this.http = http;
        this.authority = authority;
    }

    int index() {
        return index;
    }

    /** @param attemptId the same on all the nodes, so they never mix the messages of two attempts */
    void startDkg(String electionId, int threshold, String attemptId) {
        int status = send(request("/dkg")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(
                        BulletinJson.write(new DkgRequest(electionId, threshold, attemptId))))).statusCode();
        if (status == 409) {
            throw new NodeException("Lo scrutatore " + index + " ha già una chiave definitiva o ne sta creando un'altra.");
        }
        requireSuccess(status);
    }

    DkgStatus dkgStatus(String electionId) {
        HttpResponse<byte[]> response = send(request("/dkg/" + electionId).GET());
        requireSuccess(response.statusCode());
        return required(read(response.body(), DkgAnswer.class).status());
    }

    DecryptionStatus decryptionStatus(String electionId) {
        HttpResponse<byte[]> response = send(request("/decryption/" + electionId).GET());
        requireSuccess(response.statusCode());
        return required(read(response.body(), DecryptionAnswer.class).status());
    }

    /** Hash of the SEAL entry in the copy of the node; empty if the node has not received it yet. */
    Optional<SealHashPayload> seal(String electionId) {
        HttpResponse<byte[]> response = send(request("/seal/" + electionId).GET());
        if (response.statusCode() == 404) {
            return Optional.empty();
        }
        requireSuccess(response.statusCode());
        return Optional.of(open(read(response.body(), SignedAnswer.class), SealHashPayload.class));
    }

    SignedKey publicKey(String electionId) {
        HttpResponse<byte[]> response = send(request("/dkg/" + electionId + "/public").GET());
        if (response.statusCode() == 404) {
            throw new NodeException("Lo scrutatore " + index + " non ha ancora la chiave di questa elezione.");
        }
        requireSuccess(response.statusCode());
        SignedAnswer answer = read(response.body(), SignedAnswer.class);
        return new SignedKey(open(answer, DkgPublicPayload.class), answer.certificate());
    }

    private <T> T required(T status) {
        if (status == null) {
            throw wrongAnswer(null);
        }
        return status;
    }

    private <T> T open(SignedAnswer answer, Class<T> type) {
        try {
            if (authority != null) {
                answer.verify("scrutineer-" + index, authority);
            }
            return answer.read(type);
        } catch (GeneralSecurityException e) {
            throw new NodeException("La firma dello scrutatore " + index + " non è valida.", e);
        } catch (JacksonException | IllegalArgumentException e) {
            throw wrongAnswer(e);
        }
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(address + path)).timeout(TIMEOUT);
    }

    private HttpResponse<byte[]> send(HttpRequest.Builder request) {
        try {
            return http.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException e) {
            throw new NodeException("Lo scrutatore " + index + " non risponde.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new NodeException("Lo scrutatore " + index + " non risponde.", e);
        }
    }

    private void requireSuccess(int status) {
        if (status / 100 != 2) {
            throw new NodeException("Lo scrutatore " + index + " ha risposto con l'errore " + status + ".");
        }
    }

    private <T> T read(byte[] json, Class<T> type) {
        try {
            return BulletinJson.read(json, type);
        } catch (JacksonException e) {
            throw wrongAnswer(e);
        }
    }

    private NodeException wrongAnswer(Exception cause) {
        return new NodeException("La risposta dello scrutatore " + index + " non è leggibile.", cause);
    }
}

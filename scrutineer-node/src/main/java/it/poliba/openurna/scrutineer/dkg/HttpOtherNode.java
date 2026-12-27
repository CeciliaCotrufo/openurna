package it.poliba.openurna.scrutineer.dkg;

import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.bulletin.payload.DkgMessage;
import org.springframework.http.HttpStatus;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Client of the REST API of another scrutineer node.
 *
 * @param address for example {@code https://scrutineer-2:8084}
 */
record HttpOtherNode(int index, String address, HttpClient http) implements OtherNode {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    @Override
    public boolean deliver(DkgMessage message) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(address + "/dkg/messages"))
                .timeout(TIMEOUT)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(BulletinJson.write(message)))
                .build();
        int status;
        try {
            status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
        if (status == 404 || status >= 500) {
            return false;
        }
        if (status / 100 != 2) {
            throw new DkgException(HttpStatus.CONFLICT, "Scrutineer " + index + " refused the message: " + status);
        }
        return true;
    }
}
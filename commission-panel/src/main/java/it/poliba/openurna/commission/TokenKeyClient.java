package it.poliba.openurna.commission;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Reads from the identity server the public key of the voting tokens. Once it is written
 * in CONFIG, everybody uses the same key and a token cannot reveal who asked for it (RNF1).
 */
@Component
public class TokenKeyClient {

    private record TokenKey(byte[] publicKey) {
    }

    private final RestClient identityServer;

    public TokenKeyClient(@Value("${openurna.identity-server.url}") String identityServer) {
        this.identityServer = RestClient.create(identityServer);
    }

    /** @throws RestClientException if the key cannot be read */
    public byte[] tokenKey(String electionId) {
        TokenKey answer = identityServer.get()
                .uri("/elections/{id}/token-key", electionId)
                .retrieve()
                .body(TokenKey.class);
        if (answer == null) {
            throw new RestClientException("The identity server gave an empty answer");
        }
        return answer.publicKey();
    }
}

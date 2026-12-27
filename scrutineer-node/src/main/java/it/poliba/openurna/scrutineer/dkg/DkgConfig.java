package it.poliba.openurna.scrutineer.dkg;

import it.poliba.openurna.core.bulletin.client.BulletinBoard;
import it.poliba.openurna.core.bulletin.client.ComponentCertificates;
import it.poliba.openurna.core.bulletin.client.HttpBulletinBoard;
import it.poliba.openurna.core.crypto.EcdsaSigner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** Connects this node to the others and to the bulletin board. */
@Configuration
class DkgConfig {

    private static final Logger LOG = LoggerFactory.getLogger(DkgConfig.class);

    /** The panel shows a failure if the generation is not finished after this time. */
    private static final Duration TIMEOUT = Duration.ofSeconds(60);

    private final String certificatesFolder;

    DkgConfig(@Value("${openurna.board.certificates}") String certificatesFolder) {
        this.certificatesFolder = certificatesFolder;
        if (certificatesFolder.isBlank()) {
            LOG.warn("LOCAL TESTS ONLY: no TLS, and the answers are not signed");
        }
    }

    @Bean
    BulletinBoard bulletinBoard(@Value("${openurna.board.url}") String address) {
        return HttpBulletinBoard.connect(address, certificatesFolder);
    }

    @Bean
    KeyShareStore keyShareStore(@Value("${openurna.scrutineer.data-folder}") String folder,
                                @Value("${openurna.scrutineer.key-password}") String password) {
        return new KeyShareStore(Path.of(folder, "keys"), password);
    }

    @Bean
    AnswerSigner answerSigner() throws IOException {
        if (certificatesFolder.isBlank()) {
            return AnswerSigner.withoutCertificates();
        }
        Path folder = Path.of(certificatesFolder);
        return new AnswerSigner(new EcdsaSigner(new ComponentCertificates(folder).signingKey()),
                Files.readString(folder.resolve("sign.crt")));
    }

    /** The first address belongs to scrutineer 1. */
    @Bean
    DkgService dkgService(@Value("${openurna.scrutineer.index}") int index,
                          @Value("${openurna.scrutineers}") List<String> addresses,
                          KeyShareStore keys, BulletinBoard board, HttpClient http) {
        if (index < 1 || index > addresses.size()) {
            throw new IllegalArgumentException("The index of the scrutineer must be between 1 and " + addresses.size());
        }
        List<OtherNode> others = new ArrayList<>();
        for (int i = 1; i <= addresses.size(); i++) {
            if (i != index) {
                others.add(new HttpOtherNode(i, addresses.get(i - 1), http));
            }
        }
        return new DkgService(index, others, keys, board, TIMEOUT);
    }

    /** Used for the requests to the other nodes and to read the board. */
    @Bean
    HttpClient httpClient() {
        HttpClient.Builder http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(2));
        if (!certificatesFolder.isBlank()) {
            http.sslContext(new ComponentCertificates(Path.of(certificatesFolder)).sslContext());
        }
        return http.build();
    }
}
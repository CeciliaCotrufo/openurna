package it.poliba.openurna.commission.nodes;

import it.poliba.openurna.core.bulletin.client.ComponentCertificates;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.http.HttpClient;
import java.nio.file.Path;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** Connection to the scrutineer nodes, fixed in the configuration of the panel. */
@Configuration
public class NodesConfig {

    @Bean
    ScrutineerNodes scrutineerNodes(@Value("${openurna.scrutineers}") List<String> addresses,
                                    @Value("${openurna.board.certificates}") String certificatesFolder) {
        return connect(addresses, certificatesFolder);
    }

    /** The first address belongs to scrutineer 1. Without certificates there is no TLS and no signature. */
    static ScrutineerNodes connect(List<String> addresses, String certificatesFolder) {
        HttpClient.Builder http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(2));
        X509Certificate authority = null;
        if (!certificatesFolder.isBlank()) {
            ComponentCertificates certificates = new ComponentCertificates(Path.of(certificatesFolder));
            http.sslContext(certificates.sslContext());
            authority = certificates.authority();
        }
        HttpClient client = http.build();
        List<ScrutineerNode> nodes = new ArrayList<>();
        for (String address : addresses) {
            nodes.add(new ScrutineerNode(nodes.size() + 1, address, client, authority));
        }
        return new ScrutineerNodes(nodes);
    }
}

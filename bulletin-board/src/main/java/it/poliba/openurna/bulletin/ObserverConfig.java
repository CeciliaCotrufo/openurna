package it.poliba.openurna.bulletin;

import io.micrometer.core.instrument.MeterRegistry;
import it.poliba.openurna.core.bulletin.client.ComponentCertificates;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

import java.net.http.HttpClient;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

/** Attaches the observers to the board: the fixed list of the scrutineer nodes and the metrics. */
@Configuration
class ObserverConfig {

    private static final Duration RETRY_DELAY = Duration.ofSeconds(5);

    ObserverConfig(BulletinBoardService board, MeterRegistry metrics,
                   @Value("${openurna.scrutineers}") List<String> nodes,
                   @Value("${openurna.board.certificates}") String certificatesFolder) {
        HttpClient.Builder http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(2));
        if (!certificatesFolder.isBlank()) {
            http.sslContext(new ComponentCertificates(Path.of(certificatesFolder)).sslContext());
        }
        HttpClient client = http.build();
        board.attach(new MonitoringObserver(metrics));
        nodes.forEach(address -> board.attach(new ScrutineerNodeNotifier(address, client, RETRY_DELAY)));
    }
}
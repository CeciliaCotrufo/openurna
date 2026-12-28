package it.poliba.openurna.scrutineer.replica;

import it.poliba.openurna.core.bulletin.EntryReader;
import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.SenderKeys;
import it.poliba.openurna.core.bulletin.client.ComponentCertificates;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.net.http.HttpClient;
import java.nio.file.Path;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Connects the local copy to the bulletin board and to the other nodes. */
@Configuration
@EnableScheduling
class ReplicaConfig {

    @Bean
    ReplicaService replicaService(@Value("${openurna.scrutineer.data-folder}") String folder,
                                  @Value("${openurna.board.certificates}") String certificatesFolder,
                                  @Value("${openurna.board.url}") String board,
                                  @Value("${openurna.scrutineer.index}") int index,
                                  @Value("${openurna.scrutineers}") List<String> addresses,
                                  HttpClient http) {
        List<Peer> peers = new ArrayList<>();
        for (int i = 1; i <= addresses.size(); i++) {
            if (i != index) {
                String name = "scrutineer-" + i;
                peers.add(new HttpPeer(name, addresses.get(i - 1), http, signingKey(name, certificatesFolder)));
            }
        }
        return new ReplicaService(new ReplicaStore(Path.of(folder, "replica", "entries.jsonl")),
                reader(certificatesFolder), new HttpBoardSource(board, http), peers);
    }

    private static PublicKey signingKey(String component, String certificatesFolder) {
        return certificatesFolder.isBlank() ? null
                : new ComponentCertificates(Path.of(certificatesFolder, "public"))
                        .signingCertificate(component).getPublicKey();
    }

    /** Without certificates only the hashes are checked: it is enough only for the local tests. */
    private static Consumer<EntryRecord> reader(String certificatesFolder) {
        if (certificatesFolder.isBlank()) {
            return EntryReader::readWithoutSignatures;
        }
        ComponentCertificates signers = new ComponentCertificates(Path.of(certificatesFolder, "public"));
        PublicKey boardKey = signers.signingCertificate("bulletin-board").getPublicKey();
        Map<String, PublicKey> senders = new ConcurrentHashMap<>();
        SenderKeys senderKeys = sender -> senders.computeIfAbsent(sender,
                name -> signers.signingCertificate(name).getPublicKey());
        return entry -> {
            if (!entry.type().canBeWrittenBy(entry.sender())) {
                throw new IllegalStateException(entry.sender() + " cannot write " + entry.type());
            }
            EntryReader.read(entry, boardKey, senderKeys);
        };
    }
}

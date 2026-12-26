package it.poliba.openurna.commission;

import it.poliba.openurna.core.bulletin.client.BulletinBoard;
import it.poliba.openurna.core.bulletin.client.HttpBulletinBoard;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Connection to the bulletin board. */
@Configuration
public class BoardConfig {

    @Bean
    BulletinBoard bulletinBoard(@Value("${openurna.board.url}") String address,
                                @Value("${openurna.board.certificates}") String certificatesFolder) {
        return HttpBulletinBoard.connect(address, certificatesFolder);
    }
}

package it.poliba.openurna.ballotbox.publishing;

import it.poliba.openurna.core.bulletin.client.BulletinBoard;
import it.poliba.openurna.core.bulletin.client.HttpBulletinBoard;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Connection to the bulletin board and scheduled operations. */
@Configuration
@EnableConfigurationProperties(PublishingProperties.class)
public class BoardConfig {

    @Bean
    BulletinBoard bulletinBoard(@Value("${openurna.board.url}") String address,
                                @Value("${openurna.board.certificates}") String certificatesFolder) {
        return HttpBulletinBoard.connect(address, certificatesFolder);
    }

    /** The tests turn the schedule off and call the operations by themselves. */
    @Configuration
    @EnableScheduling
    @ConditionalOnProperty(name = "openurna.board.scheduled", matchIfMissing = true)
    static class Schedule {
    }
}

package it.poliba.openurna.ballotbox;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Lets only the pages of the voting app send a ballot from the browser (CORS), without
 * credentials: the session of the identity server must never arrive here (RNF1).
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    private final String votingApp;

    public CorsConfig(@Value("${openurna.voting-app.url}") String votingApp) {
        this.votingApp = votingApp;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/ballots")
                .allowedOrigins(votingApp)
                .allowedMethods("POST")
                .allowedHeaders("Content-Type")
                .allowCredentials(false);
    }
}

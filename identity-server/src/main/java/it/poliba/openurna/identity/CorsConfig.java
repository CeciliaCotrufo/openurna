package it.poliba.openurna.identity;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Lets only the pages of the voting app call this server from the browser with the
 * student's session (CORS).
 */
@Configuration
public class CorsConfig {

    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${openurna.voting-app.url}") String votingApp) {
        CorsConfiguration votingAppOnly = new CorsConfiguration();
        votingAppOnly.setAllowedOrigins(List.of(votingApp));
        votingAppOnly.setAllowedMethods(List.of("GET", "POST"));
        votingAppOnly.setAllowedHeaders(List.of("Content-Type", "X-XSRF-TOKEN"));
        votingAppOnly.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/me/**", votingAppOnly);
        source.registerCorsConfiguration("/elections/**", votingAppOnly);
        source.registerCorsConfiguration("/logout", votingAppOnly);
        return source;
    }
}

package it.poliba.openurna.identity;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.client.oidc.authentication.OidcIdTokenDecoderFactory;
import org.springframework.security.oauth2.client.oidc.authentication.OidcIdTokenValidator;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoderFactory;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Access rules of the identity server (RF3, RNF3).
 * <p>
 * Authentication is delegated to the university identity provider (Federated
 * Identity): this server never handles student passwords.
 */
@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health").permitAll()
                        .anyRequest().authenticated())
                .oauth2Login(Customizer.withDefaults());
        return http.build();
    }

    /**
     * Decoder of the ID tokens. Without {@code issuer-uri} Spring Security does
     * not compare the {@code iss} claim, so the check is added here.
     */
    @Bean
    JwtDecoderFactory<ClientRegistration> idTokenDecoderFactory(
            @Value("${openurna.identity.issuer}") String issuer) {
        OidcIdTokenDecoderFactory factory = new OidcIdTokenDecoderFactory();
        factory.setJwtValidatorFactory(registration -> idTokenValidator(registration, issuer));
        return factory;
    }

    static OAuth2TokenValidator<Jwt> idTokenValidator(ClientRegistration registration, String issuer) {
        return JwtValidators.createDefaultWithValidators(
                new OidcIdTokenValidator(registration),
                new JwtIssuerValidator(issuer));
    }
}
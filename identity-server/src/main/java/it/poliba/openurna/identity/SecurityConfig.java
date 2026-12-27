package it.poliba.openurna.identity;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.client.oidc.authentication.OidcIdTokenDecoderFactory;
import org.springframework.security.oauth2.client.oidc.authentication.OidcIdTokenValidator;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoderFactory;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Access rules of the identity server (RF3, RNF3).
 * <p>
 * Authentication is delegated to the university identity provider (Federated
 * Identity): this server never handles student passwords. The active profile
 * selects the protocol: {@code dev} for OIDC, {@code idem} for SAML.
 */
@Configuration
public class SecurityConfig {

    /** Address registered in Keycloak for the return after the logout: it goes back to the voting app. */
    private static final String HOME = "http://localhost:8081/";

    @Bean
    @Profile("dev")
    SecurityFilterChain oidcFilterChain(HttpSecurity http,
                                        @Value("${openurna.identity.issuer}") String issuer) throws Exception {
        return accessRules(http)
                .oauth2Login(Customizer.withDefaults())
                .logout(logout -> logout.logoutSuccessHandler(keycloakLogout(issuer)))
                .build();
    }

    @Bean
    @Profile("idem")
    SecurityFilterChain samlFilterChain(HttpSecurity http) throws Exception {
        return accessRules(http)
                .saml2Login(Customizer.withDefaults())
                .logout(logout -> logout.logoutSuccessHandler(
                        (request, response, session) -> answerWithNextPage(response, HOME)))
                .build();
    }

    /** Also closes the session of Keycloak: otherwise the next login would enter with the same account. */
    private static LogoutSuccessHandler keycloakLogout(String issuer) {
        return (request, response, session) -> {
            UriComponentsBuilder url = UriComponentsBuilder.fromUriString(issuer + "/protocol/openid-connect/logout")
                    .queryParam("post_logout_redirect_uri", HOME);
            if (session != null && session.getPrincipal() instanceof OidcUser user) {
                url.queryParam("id_token_hint", user.getIdToken().getTokenValue());
            }
            answerWithNextPage(response, url.encode().toUriString());
        };
    }

    /** The voting app calls the logout with a script, which cannot follow a redirect to another server. */
    private static void answerWithNextPage(HttpServletResponse response, String url) throws IOException {
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"nextPage\":\"" + url + "\"}");
    }

    /** Access rules shared by the two login protocols. */
    private static HttpSecurity accessRules(HttpSecurity http) throws Exception {
        return http
                .authorizeHttpRequests(auth -> auth
                        // Otherwise an error like 404 would become a redirect to the login
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/", "/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.GET, "/elections/*/token-key").permitAll()
                        .anyRequest().authenticated())
                .csrf(csrf -> csrf.spa())
                .cors(Customizer.withDefaults());
    }

    /**
     * Decoder of the ID tokens. Without {@code issuer-uri} Spring Security does
     * not compare the {@code iss} claim, so the check is added here.
     */
    @Bean
    @Profile("dev")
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
package it.poliba.openurna.commission;

import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.authority.mapping.GrantedAuthoritiesMapper;
import org.springframework.security.oauth2.client.oidc.authentication.OidcIdTokenDecoderFactory;
import org.springframework.security.oauth2.client.oidc.authentication.OidcIdTokenValidator;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUserAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoderFactory;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Access rules of the panel (RBAC): only the members of the electoral commission
 * can enter. The role is assigned in Keycloak and read from the ID token.
 */
@Configuration
public class SecurityConfig {

    private static final String PANEL_URL = "http://localhost:8088/";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, LogoutSuccessHandler keycloakLogout) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        // Error pages must be visible also to those who cannot enter
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/actuator/health", "/panel.css").permitAll()
                        .anyRequest().hasRole("COMMISSION"))
                .oauth2Login(Customizer.withDefaults())
                .logout(logout -> logout.logoutSuccessHandler(keycloakLogout));
        return http.build();
    }

    /** Turns the "commission" role of Keycloak into the ROLE_COMMISSION authority. */
    @Bean
    GrantedAuthoritiesMapper keycloakRoles() {
        return authorities -> authorities.stream()
                .filter(OidcUserAuthority.class::isInstance)
                .map(authority -> ((OidcUserAuthority) authority).getIdToken().getClaimAsStringList("roles"))
                .filter(Objects::nonNull)
                .flatMap(List::stream)
                .filter("commission"::equals)
                .map(role -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_COMMISSION"))
                .collect(Collectors.toSet());
    }

    /** Also closes the session of Keycloak: otherwise the next login would ask no password. */
    @Bean
    LogoutSuccessHandler keycloakLogout(@Value("${openurna.commission.issuer}") String issuer) {
        return (request, response, authentication) -> {
            UriComponentsBuilder url = UriComponentsBuilder.fromUriString(issuer + "/protocol/openid-connect/logout")
                    .queryParam("post_logout_redirect_uri", PANEL_URL);
            if (authentication != null && authentication.getPrincipal() instanceof OidcUser user) {
                url.queryParam("id_token_hint", user.getIdToken().getTokenValue());
            }
            response.sendRedirect(url.encode().toUriString());
        };
    }

    /**
     * Decoder of the ID tokens. Without {@code issuer-uri} Spring Security does
     * not compare the {@code iss} claim, so the check is added here.
     */
    @Bean
    JwtDecoderFactory<ClientRegistration> idTokenDecoderFactory(
            @Value("${openurna.commission.issuer}") String issuer) {
        OidcIdTokenDecoderFactory factory = new OidcIdTokenDecoderFactory();
        factory.setJwtValidatorFactory(registration -> JwtValidators.createDefaultWithValidators(
                new OidcIdTokenValidator(registration),
                new JwtIssuerValidator(issuer)));
        return factory;
    }
}

package rw.ragis.security.internal;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import rw.ragis.audit.SecurityEventRecorder;
import tools.jackson.databind.json.JsonMapper;

/**
 * Stateless OAuth 2.0 resource server. Tokens are issued by Keycloak (or the approved government
 * IAM) for the {@code ragis-api} audience. Coarse role checks happen here and in
 * {@code @PreAuthorize}; attribute-based checks (facility assignment, jurisdiction) happen in each
 * module's access policy. Nothing relies on the frontend for enforcement.
 *
 * <p>CSRF protection is not applicable to this API: it accepts only bearer tokens, never cookies.
 * The Next.js BFF that holds user sessions applies CSRF protection on its own endpoints.
 */
@Configuration
@EnableMethodSecurity
class SecurityConfiguration {

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, SecurityEventRecorder events, JsonMapper json) throws Exception {
        JwtAuthenticationConverter jwtConverter = new JwtAuthenticationConverter();
        jwtConverter.setJwtGrantedAuthoritiesConverter(new RagisAuthoritiesConverter());

        http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(h -> h
                        .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
                        .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)))
                .authorizeHttpRequests(auth -> auth
                        // Management endpoints are served on the separate, internal-only management port.
                        .requestMatchers("/actuator/health/**", "/actuator/health", "/actuator/info",
                                "/actuator/prometheus").permitAll()
                        // OpenAPI docs: enabled only by configuration (off by default and in prod).
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        // Reference data needed by the public guest registration flow.
                        .requestMatchers("/api/v1/public/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(rs -> rs
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtConverter))
                        .authenticationEntryPoint((request, response, ex) -> {
                            events.record(SecurityEventRecorder.Type.AUTHENTICATION_FAILED,
                                    SecurityEventRecorder.Severity.LOW, ex.getClass().getSimpleName());
                            ProblemResponses.write(response, json, HttpStatus.UNAUTHORIZED, "auth.unauthenticated",
                                    "A valid access token is required.");
                        })
                        .accessDeniedHandler((request, response, ex) -> {
                            events.record(SecurityEventRecorder.Type.ACCESS_DENIED,
                                    SecurityEventRecorder.Severity.MEDIUM, "filter-chain");
                            ProblemResponses.write(response, json, HttpStatus.FORBIDDEN, "auth.forbidden",
                                    "You are not permitted to perform this action.");
                        }));
        return http.build();
    }
}

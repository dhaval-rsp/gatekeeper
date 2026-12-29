package in.dhavalrsp.gatekeeper.management.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {

        http.csrf(csrf -> csrf.disable())
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/health", "/api/auth/login").permitAll()
                        .requestMatchers("/api/platform/**").hasRole("PLATFORM_ADMIN")
                        .requestMatchers("/api/tenant/**").hasRole("TENANT_ADMIN")
                        .requestMatchers("/api/gateway/**").hasRole("GATEWAY_SERVICE")
                        .anyRequest().authenticated()
                )
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(jwt -> jwt
                                .jwtAuthenticationConverter(jwtAuthenticationConverter())));

        return http.build();
    }

    /*
    @Bean - registers the returned SecurityFilterChain as a Spring bean so Spring Security applies
        these rules to every incoming HTTP request.

    SecurityFilterChain - defines the sequence of security filters (CSRF check, session handling, authorization, JWT validation)
        that every request passes through.

    http.csrf(csrf -> csrf.disable()) -
        disables CSRF protection because this is a stateless REST API using JWT headers, not cookie-based browser sessions.

    sessionManagement(...STATELESS) -
        stops Spring from creating or storing HTTP sessions on the server; every request must carry its own JWT token.

    authorizeHttpRequests(...) -
        defines URL-level access rules, evaluated from top to bottom (first match wins):

        - /health, /api/auth/login -> permitAll(): public endpoints, no token required.
        - /api/platform/** -> hasRole("PLATFORM_ADMIN"): only JWTs with authority ROLE_PLATFORM_ADMIN are allowed.
        - /api/tenant/** -> hasRole("TENANT_ADMIN"): only JWTs with authority ROLE_TENANT_ADMIN are allowed.
        - /api/gateway/** -> hasRole("GATEWAY_SERVICE"): only JWTs with authority ROLE_GATEWAY_SERVICE are allowed.
        - anyRequest().authenticated() -> any other URL still requires a valid JWT token (any role).

    oauth2ResourceServer(...jwt(...)) -
        enables JWT authentication so Spring reads the "Authorization: Bearer <token>" header and validates it using the JwtDecoder bean.

    jwtAuthenticationConverter(...) -
        plugs in our custom converter method to turn the JWT's "role" claim into a Spring Security authority ("ROLE_<role>") so hasRole(...) works.

    return http.build() - builds and returns the final configured SecurityFilterChain object to Spring.
    */

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /*
    PasswordEncoder
        -> Spring Security interface with encode(rawPassword) to hash passwords and matches(rawPassword, encodedPassword) to verify them.

    BCryptPasswordEncoder
        -> industry-standard hashing algorithm that adds a random salt per password and is intentionally slow to resist brute-force attacks.

    Note: BCrypt is one-way hashing (not encryption), so the original plain-text password can never be reversed from the stored password_hash.
    */
    
    @Bean
    public JwtEncoder jwtEncoder(@Value("${security.jwt.secret}") String secret) {
        SecretKey secretKey = new SecretKeySpec(
                secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        return NimbusJwtEncoder.withSecretKey(secretKey).algorithm(MacAlgorithm.HS256).build();
    }

    /*
    JwtEncoder
        -> Spring Security interface used during login (in AuthenticationService) to create and sign JWT tokens.

    @Value("${security.jwt.secret}") String secret
        -> injects the secret key string defined in application.properties under security.jwt.secret.

    SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256")
        -> converts the secret string into UTF-8 bytes and wraps it as a symmetric cryptographic key for the HMAC-SHA256 algorithm.

    NimbusJwtEncoder.withSecretKey(secretKey).algorithm(MacAlgorithm.HS256).build()
        -> builds the Nimbus JWT encoder configured to sign tokens using HS256 (HMAC with SHA-256).

    Note: Because HS256 is symmetric, the exact same secret key is used both to sign tokens here and to verify them in jwtDecoder.
    */

    @Bean
    public JwtDecoder jwtDecoder(@Value("${security.jwt.secret}") String secret) {
        SecretKey secretKey = new SecretKeySpec(
                secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        return NimbusJwtDecoder.withSecretKey(secretKey).macAlgorithm(MacAlgorithm.HS256).build();
    }

    private Converter<Jwt, AbstractAuthenticationToken> jwtAuthenticationConverter() {
        return jwt -> {
            String role = jwt.getClaimAsString("role");
            return new JwtAuthenticationToken(jwt,
                    Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + role)), jwt.getSubject());
        };
    }

}

package in.dhavalrsp.gatekeeper.management.service;

import in.dhavalrsp.gatekeeper.management.dto.requestDto.LoginRequest;
import in.dhavalrsp.gatekeeper.management.dto.responseDto.LoginResponse;
import in.dhavalrsp.gatekeeper.management.entity.ManagementUser;
import in.dhavalrsp.gatekeeper.management.entity.OrganizationStatus;
import in.dhavalrsp.gatekeeper.management.exception.ApiException;
import in.dhavalrsp.gatekeeper.management.repository.ManagementUserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class AuthenticationService {

    private final ManagementUserRepository managementUserRepository;
    private final PasswordEncoder passwordEncoder;
    // Verifies raw login passwords against the stored password_hash

    private final JwtEncoder jwtEncoder;
    // interface, responsible for encoding a JWT into its compact representation and signing it

    private final long expirationSeconds;
    // Controls how long the issued JWT remains valid (keeping tokens short-lived is a core JWT security practice)

    public AuthenticationService(ManagementUserRepository managementUserRepository,
                                 PasswordEncoder passwordEncoder, JwtEncoder jwtEncoder,
                                 @Value("${security.jwt.expiration-seconds}") long expirationSeconds) {

        //(@Value("${security.jwt.expiration-seconds}")):
            // reads the TTL from application.properties (currently 3600 seconds = 1 hour).

        this.managementUserRepository = managementUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.expirationSeconds = expirationSeconds;
    }

    /*Centralizes the `401 Unauthorized` exception with a generic error message (`"Invalid username or password"`).
    Returning the same message whether the username is missing, disabled, or the
    password is wrong prevents leaking which field failed.*/

    private RuntimeException invalidCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "Invalid username or password");
    }

    // login method --> Accepts a `LoginRequest` DTO and returns a `LoginResponse` DTO.
    // login method --> return type : response dto || parameter type : request dto
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request){

        // searching and assigning user into user variable
        ManagementUser user = managementUserRepository.findByUsername(request.getUsername())
                .orElseThrow(() -> invalidCredentials());

        // if user is not enabled or raw password is incorrect throw an error
        if(!user.isEnabled() || !passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw invalidCredentials();
        }

        // if user organization is not null i.e tenant admin and user organization is not active throw an error
        if(user.getOrganization() != null && user.getOrganization().getStatus() != OrganizationStatus.ACTIVE) {
            throw new ApiException(HttpStatus.FORBIDDEN, "The organization is not active");
        }

        Instant issuedAt = Instant.now();
        // Captures the current UTC timestamp

        String role = user.getRole().getName();
        // get user role then from role get role name [PLATFORM_ADMIN etc]

        Long organizationId = user.getOrganization() == null ? null : user.getOrganization().getId();
        // it's null for PLATFORM_ADMIN and GATEWAY_SERVICE, and non-null only for TENANT_ADMIN.

        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer("gatekeeper-api-management")
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plusSeconds(expirationSeconds))
                .subject(user.getUsername())
                .claim("role", role);

        /*
        JwtClaimsSet.builder()
            -> builds the JWT payload (claims = pieces of info stored inside the token):
                - issuer ("iss"): identifies this service as the token issuer.
                - issuedAt ("iat"): timestamp when the token was created.
                - expiresAt ("exp"): timestamp when the token expires (issuedAt + expirationSeconds).
                - subject ("sub"): the username (later read by jwt.getSubject() in SecurityConfig).
                - claim("role", role): custom claim used by jwtAuthenticationConverter to grant ROLE_<role>.
        */

        if(organizationId != null) {
            claims.claim("organizationId", organizationId);
            // adds organizationId only for TENANT_ADMIN tokens (later read by TenantContext to scope requests to that tenant).
        }

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        // creates the JWT header specifying the HS256 signing algorithm (must match SecurityConfig's jwtEncoder/jwtDecoder).

        String token = jwtEncoder.encode(
                JwtEncoderParameters.from(header, claims.build())).getTokenValue();
        // signs the header + claims with the secret key and returns the final compact JWT string ("header.payload.signature").

        return new LoginResponse(token, "Bearer", expirationSeconds, role, organizationId);
        // returns the JWT, token type ("Bearer"), expiry in seconds, user role, and organizationId (null for platform/gateway accounts).
    }
}


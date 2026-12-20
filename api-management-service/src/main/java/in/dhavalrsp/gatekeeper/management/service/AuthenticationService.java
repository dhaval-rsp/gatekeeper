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
    private final PasswordEncoder passwordEncoder; // Verifies raw login passwords against the stored password_hash
    private final JwtEncoder jwtEncoder; // interface, responsible for encoding a JWT into its compact representation and signing it
    private final long expirationSeconds; // Controls how long the issued JWT remains valid (keeping tokens short-lived is a core JWT security practice)

    public AuthenticationService(ManagementUserRepository managementUserRepository,
                                 PasswordEncoder passwordEncoder, JwtEncoder jwtEncoder,
                                 @Value("${security.jwt.expiration-seconds}") long expirationSeconds) {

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

        // if user is not enalbed or raw password is incorrect throw an error
        if(!user.isEnabled() || !passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw invalidCredentials();
        }

        // if user organization is not null i.e tenant admin and user organization is not active throw an error
        if(user.getOrganization() != null && user.getOrganization().getStatus() != OrganizationStatus.ACTIVE) {
            throw new ApiException(HttpStatus.FORBIDDEN, "The organization is not active");
        }

        Instant issuedAt = Instant.now(); // Captures the current UTC timestamp
        String role = user.getRole().getName(); // get user role then from role get role name [PLATFORM_ADMIN etc]
        Long organizationId = user.getOrganization() == null ? null : user.getOrganization().getId();

        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer("gatekeeper-api-management")
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plusSeconds(expirationSeconds))
                .subject(user.getUsername())
                .claim("role", role);

        if(organizationId != null) {
            claims.claim("organizationId", organizationId);
        }

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(
                JwtEncoderParameters.from(header, claims.build())).getTokenValue();

        return new LoginResponse(token, "Bearer", expirationSeconds, role, organizationId);
    }
}

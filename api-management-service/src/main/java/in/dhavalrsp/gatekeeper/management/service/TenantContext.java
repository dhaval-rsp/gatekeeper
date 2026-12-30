package in.dhavalrsp.gatekeeper.management.service;

import in.dhavalrsp.gatekeeper.management.entity.Organization;
import in.dhavalrsp.gatekeeper.management.entity.OrganizationStatus;
import in.dhavalrsp.gatekeeper.management.exception.ApiException;
import in.dhavalrsp.gatekeeper.management.repository.OrganizationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Component
public class TenantContext {

    private final OrganizationRepository organizationRepository;

    public TenantContext(OrganizationRepository organizationRepository) {
        this.organizationRepository = organizationRepository;
    }

    public Organization getOrganization() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        // fetches the authenticated user for the current HTTP request (set earlier by Spring Security after validating the JWT in SecurityConfig).

        if(!(authentication instanceof JwtAuthenticationToken)) {
            // safety check to ensure the caller authenticated with a JWT; rejects with 403 Forbidden if not.

            throw new ApiException(HttpStatus.FORBIDDEN, "Tenant identity is missing");
        }

        Long organizationId =
                ((JwtAuthenticationToken) authentication).getToken().getClaim("organizationId");
        // extracts the custom "organizationId" claim embedded in the JWT during login (only TENANT_ADMIN tokens carry this claim).

        if(organizationId == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Tenant identity is missing");
        }

        Organization organization =
                organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "Organization does not exist"));

        if(organization.getStatus() != OrganizationStatus.ACTIVE) {
            throw new ApiException(HttpStatus.FORBIDDEN, "The organization is not active");
        }

        return organization;
        // returns the verified tenant Organization so callers always operate on their own organization only.
    }
}
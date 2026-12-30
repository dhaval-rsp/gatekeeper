package in.dhavalrsp.gatekeeper.management.controller;

import in.dhavalrsp.gatekeeper.management.dto.requestDto.TenantOrganizationRequest;
import in.dhavalrsp.gatekeeper.management.dto.responseDto.OrganizationResponse;
import in.dhavalrsp.gatekeeper.management.service.OrganizationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tenant/organization") // endpoint allowed only for "TENANT_ADMIN"
public class TenantOrganizationController {

    // constructor injection to get service layer bean
    private final OrganizationService organizationService;

    public TenantOrganizationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    //---------------------------------------------------------------------------------//
    // ********** OWN ORGANIZATION READ/UPDATE METHODS USED BY TENANT ADMIN ********** //
    //---------------------------------------------------------------------------------//
    // Note: no {id} is passed in the URL; the service identifies the tenant's organization from the JWT's organizationId claim (via TenantContext).

    // tenant fetching its organization
    @GetMapping
    public ResponseEntity<OrganizationResponse> getOwnOrganization() {
        return ResponseEntity.ok(organizationService.getOwnOrganization());
        // returns OrganizationResponse DTO from service layer
    }

    // tenant updating its organization
    @PutMapping
    public ResponseEntity<OrganizationResponse> updateOwnOrganization(
            @Valid @RequestBody TenantOrganizationRequest request) {
        // request body takes only name because tenant admin can change only the org name (not slug or status)

        return ResponseEntity.ok(organizationService.updateOwnOrganization(request));
        // returns OrganizationResponse DTO from service layer
    }
}

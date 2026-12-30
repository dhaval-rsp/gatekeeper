package in.dhavalrsp.gatekeeper.management.controller;

import in.dhavalrsp.gatekeeper.management.service.OrganizationService;
import in.dhavalrsp.gatekeeper.management.dto.requestDto.OrganizationRequest;
import in.dhavalrsp.gatekeeper.management.dto.responseDto.OrganizationResponse;
import in.dhavalrsp.gatekeeper.management.dto.requestDto.OrganizationStatusRequest;
import in.dhavalrsp.gatekeeper.management.dto.requestDto.TenantAdminRequest;
import in.dhavalrsp.gatekeeper.management.dto.responseDto.TenantAdminResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/platform/organizations") // endpoint allowed only for "PLATFORM_ADMIN"
public class PlatformOrganizationController {

    private final OrganizationService organizationService;

    public PlatformOrganizationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    // ALL THESE METHODS ARE ACCESSIBLE FOR PLATFORM_ADMIN ONLY

    //-------------------------------------------------//
    // ********** ORGANIZATION CRUD METHODS ********** //
    //-------------------------------------------------//

    // CREATE --> creates a new organization in PENDING status (returns 201 Created)
    @PostMapping
    public ResponseEntity<OrganizationResponse> create(
            @Valid @RequestBody OrganizationRequest request) {
        // OrganizationRequest JSON body accepts 2 fields: name and slug --> check OrganizationRequest

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(organizationService.create(request));
        // returns OrganizationResponse DTO from the service layer
    }

    // FINDALL --> returns a list of all non-deleted organizations
    @GetMapping
    public ResponseEntity<List<OrganizationResponse>> findAll() {
        return ResponseEntity.ok(organizationService.findAll());
        // returns list of OrganizationResponse DTOs
    }

    // FIND --> gets a particular organization using id
    @GetMapping("/{id}") // takes id from the URL path (@PathVariable)
    public ResponseEntity<OrganizationResponse> findById(@PathVariable Long id) {
        return ResponseEntity.ok(organizationService.findById(id));
        // returns OrganizationResponse DTO
    }

    // UPDATE --> updates organization using id + OrganizationRequest JSON body
    @PutMapping("/{id}")
    public ResponseEntity<OrganizationResponse> update(@PathVariable Long id,
                                                       @Valid @RequestBody OrganizationRequest request) {
        // OrganizationRequest JSON body accepts 2 fields: name and slug

        return ResponseEntity.ok(organizationService.update(id, request));
        // returns OrganizationResponse DTO
    }

    // CHANGESTATUS --> updates status using id + OrganizationStatusRequest JSON body
    @PatchMapping("/{id}/status")
    public ResponseEntity<OrganizationResponse> changeStatus(@PathVariable Long id,
                                                             @Valid @RequestBody
                                                             OrganizationStatusRequest request) {
        // JSON body takes only status (enum)
        // DELETED status is rejected here — use DELETE /{id} to soft-delete

        return ResponseEntity.ok(organizationService.changeStatus(id, request));
    }

    // DELETE --> soft-deletes organization (sets status to DELETED and records deleted_at; returns 204 No Content)
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        organizationService.delete(id);
        return ResponseEntity.noContent().build();
    }

    //-------------------------------------------------//
    // ********** TENANT ADMIN CRUD METHODS ********** //
    //-------------------------------------------------//
    // Note: each organization can have only one tenant admin.

    // CREATETENANTADMIN --> creates the tenant admin for an organization (returns 201 Created)
    @PostMapping("/{organizationId}/tenant-admin")
    public ResponseEntity<TenantAdminResponse> createTenantAdmin(@PathVariable Long organizationId,
                                                                 @Valid @RequestBody TenantAdminRequest request) {
        // TenantAdminRequest JSON body accepts: username, password, and enabled (defaults to true)

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(organizationService.createTenantAdmin(organizationId, request));
        // returns TenantAdminResponse DTO
    }

    // GETTENANTADMIN --> gets the tenant admin using organizationId from the URL path
    @GetMapping("/{organizationId}/tenant-admin")
    public ResponseEntity<TenantAdminResponse> getTenantAdmin(@PathVariable Long organizationId) {
        return ResponseEntity.ok(organizationService.getTenantAdmin(organizationId));
    }

    // UPDATETENANTADMIN --> updates the tenant admin using organizationId + TenantAdminRequest JSON body
    @PutMapping("/{organizationId}/tenant-admin")
    public ResponseEntity<TenantAdminResponse> updateTenantAdmin(@PathVariable Long organizationId,
                                                                 @Valid @RequestBody TenantAdminRequest request) {
        // TenantAdminRequest JSON body accepts: username, password, and enabled (defaults to true)

        return ResponseEntity.ok(organizationService.updateTenantAdmin(organizationId, request));
    }

    // DELETETENANTADMIN --> permanently deletes the organization's tenant admin (returns 204 No Content)
    @DeleteMapping("/{organizationId}/tenant-admin")
    public ResponseEntity<Void> deleteTenantAdmin(@PathVariable Long organizationId) {
        organizationService.deleteTenantAdmin(organizationId);
        return ResponseEntity.noContent().build();
    }




}

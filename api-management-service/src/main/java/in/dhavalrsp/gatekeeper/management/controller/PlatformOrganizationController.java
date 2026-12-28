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
@RequestMapping("/api/platform/organizations") // end point allowed only for "PLATFORM_ADMIN"
public class PlatformOrganizationController {

    private final OrganizationService organizationService;

    public PlatformOrganizationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    // ALL THESE METHODS ARE ACCESSIBLE FOR PLATFORM_ADMIN ONLY

    //-------------------------------------------------//
    // ********** ORGANIZATION CRUD METHODS ********** //
    //-------------------------------------------------//

    // CREATE --> creating organization
    @PostMapping
    public ResponseEntity<OrganizationResponse> create(
            @Valid @RequestBody OrganizationRequest request) {

        // request object of org request take only 2 prams name and slug --> check OrganizationRequest
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(organizationService.create(request));
    }

    // FINDALL --> list of all organization
    @GetMapping
    public ResponseEntity<List<OrganizationResponse>> findAll() {
        return ResponseEntity.ok(organizationService.findAll());
    }

    // FIND --> getting particular organization using id
    @GetMapping("/{id}")
    public ResponseEntity<OrganizationResponse> findById(@PathVariable Long id) {
        return ResponseEntity.ok(organizationService.findById(id));
    }

    // UPDATE --> update using organization id + org request parms
    @PutMapping("/{id}")
    public ResponseEntity<OrganizationResponse> update(@PathVariable Long id,
                                                       @Valid @RequestBody OrganizationRequest request) {

        // from request object taking name and slug params only
        return ResponseEntity.ok(organizationService.update(id, request));
    }

    // CHANGESTATUS --> updating status using organization id + request parms
    @PatchMapping("/{id}/status")
    public ResponseEntity<OrganizationResponse> changeStatus(@PathVariable Long id,
                                                             @Valid @RequestBody
                                                             OrganizationStatusRequest request) {

        // request params takes status only, status is enum
        return ResponseEntity.ok(organizationService.changeStatus(id, request));
    }

    // DELETE --> delete organization using id
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        organizationService.delete(id);
        return ResponseEntity.noContent().build();
    }

    //-------------------------------------------------//
    // ********** TENANT ADMIN CRUD METHODS ********** //
    //-------------------------------------------------//

    // CREATETENANTADMIN --> creating tenant admin using org id + tenant admin request parms
    @PostMapping("/{organizationId}/tenant-admin")
    public ResponseEntity<TenantAdminResponse> createTenantAdmin(@PathVariable Long organizationId,
                                                                 @Valid @RequestBody TenantAdminRequest request) {

        // TenantAdminRequest request params takes only name and password only
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(organizationService.createTenantAdmin(organizationId, request));
    }

    @GetMapping("/{organizationId}/tenant-admin")
    public ResponseEntity<TenantAdminResponse> getTenantAdmin(@PathVariable Long organizationId) {
        return ResponseEntity.ok(organizationService.getTenantAdmin(organizationId));
    }

    @PutMapping("/{organizationId}/tenant-admin")
    public ResponseEntity<TenantAdminResponse> updateTenantAdmin(@PathVariable Long organizationId,
                                                                 @Valid @RequestBody TenantAdminRequest request) {
        return ResponseEntity.ok(organizationService.updateTenantAdmin(organizationId, request));
    }

    @DeleteMapping("/{organizationId}/tenant-admin")
    public ResponseEntity<Void> deleteTenantAdmin(@PathVariable Long organizationId) {
        organizationService.deleteTenantAdmin(organizationId);
        return ResponseEntity.noContent().build();
    }




}

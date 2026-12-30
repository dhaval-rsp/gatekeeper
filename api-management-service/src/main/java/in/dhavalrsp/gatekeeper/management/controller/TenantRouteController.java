package in.dhavalrsp.gatekeeper.management.controller;

import in.dhavalrsp.gatekeeper.management.dto.requestDto.RouteRequest;
import in.dhavalrsp.gatekeeper.management.dto.requestDto.RouteStatusRequest;
import in.dhavalrsp.gatekeeper.management.dto.responseDto.AuditRecordResponse;
import in.dhavalrsp.gatekeeper.management.dto.responseDto.RouteResponse;
import in.dhavalrsp.gatekeeper.management.dto.responseDto.RouteVersionResponse;
import in.dhavalrsp.gatekeeper.management.service.RouteService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/tenant") // endpoint prefix allowed only for "TENANT_ADMIN"
public class TenantRouteController {

    private final RouteService routeService;

    public TenantRouteController(RouteService routeService) {
        this.routeService = routeService;
    }

    //-------------------------------------------------//
    // ********** ROUTE CRUD METHODS ********** //
    //-------------------------------------------------//
    // Note: all endpoints automatically scope to the caller's organization via the JWT's organizationId claim (TenantContext).

    // CREATE --> creates a route for the caller's organization as version 1, saves a CREATED snapshot + audit record (returns 201 Created)
    @PostMapping("/routes")
    public ResponseEntity<RouteResponse> create(@Valid @RequestBody RouteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(routeService.create(request));
    }

    // FINDALL --> fetches all routes belonging to the caller's organization
    @GetMapping("/routes")
    public ResponseEntity<List<RouteResponse>> findAll() {
        return ResponseEntity.ok(routeService.findAllForTenant());
    }

    // FINDBYID --> fetches one route by its database primary key (Long id), only if owned by the caller's organization
    @GetMapping("/routes/{id}")
    public ResponseEntity<RouteResponse> findById(@PathVariable Long id) {
        return ResponseEntity.ok(routeService.findById(id));
    }

    // UPDATE --> updates a route by Long id (routeId cannot be changed); increments version and saves an UPDATED snapshot + audit record
    @PutMapping("/routes/{id}")
    public ResponseEntity<RouteResponse> update(@PathVariable Long id,
                                                @Valid @RequestBody RouteRequest request) {
        return ResponseEntity.ok(routeService.update(id, request));
    }

    // CHANGESTATUS --> toggles only the active flag (RouteStatusRequest JSON body); increments version and saves ACTIVATED/DEACTIVATED snapshot + audit record
    @PatchMapping("/routes/{id}/status")
    public ResponseEntity<RouteResponse> changeStatus(@PathVariable Long id,
                                                      @Valid @RequestBody RouteStatusRequest request) {
        return ResponseEntity.ok(routeService.changeStatus(id, request));
    }

    // DELETE --> saves a final DELETED snapshot + audit record, then deletes the route row from api_routes (returns 204 No Content)
    @DeleteMapping("/routes/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        routeService.delete(id);
        return ResponseEntity.noContent().build();
    }

    //---------------------------------------------------------//
    // ********** ROUTE HISTORY & AUDIT ENDPOINTS ********** //
    //---------------------------------------------------------//

    // GETVERSION --> fetches all saved configuration snapshots for a route, newest first
    // Note: uses the string routeId (not numeric DB id) so history remains accessible even after the route is deleted
    @GetMapping("/route-versions/{routeId}")
    public ResponseEntity<List<RouteVersionResponse>> getVersions(
            @PathVariable String routeId) {
        return ResponseEntity.ok(routeService.getVersions(routeId));
    }

    // GETAUDITRECORDS --> fetches all control-plane audit records for the caller's organization, newest first
    @GetMapping("/audit-records")
    public ResponseEntity<List<AuditRecordResponse>> getAuditRecords() {
        return ResponseEntity.ok(routeService.getAuditRecords());
    }
}

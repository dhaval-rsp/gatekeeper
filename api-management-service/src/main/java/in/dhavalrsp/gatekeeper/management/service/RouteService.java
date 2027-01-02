package in.dhavalrsp.gatekeeper.management.service;

import in.dhavalrsp.gatekeeper.management.dto.requestDto.HeaderRuleRequest;
import in.dhavalrsp.gatekeeper.management.dto.requestDto.RouteRequest;
import in.dhavalrsp.gatekeeper.management.dto.requestDto.RouteStatusRequest;
import in.dhavalrsp.gatekeeper.management.dto.responseDto.AuditRecordResponse;
import in.dhavalrsp.gatekeeper.management.dto.responseDto.RouteResponse;
import in.dhavalrsp.gatekeeper.management.dto.responseDto.RouteVersionResponse;
import in.dhavalrsp.gatekeeper.management.entity.*;
import in.dhavalrsp.gatekeeper.management.event.GatewayConfigurationEventService;
import in.dhavalrsp.gatekeeper.management.exception.ApiException;
import in.dhavalrsp.gatekeeper.management.repository.ApiRouteRepository;
import in.dhavalrsp.gatekeeper.management.repository.ControlPlaneAuditRecordRepository;
import in.dhavalrsp.gatekeeper.management.repository.RouteConfigurationVersionRepository;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class RouteService {

    private final ApiRouteRepository apiRouteRepository;
    // reads/writes routes in api_routes table

    private final RouteConfigurationVersionRepository versionRepository;
    // stores/loads JSON snapshots in route_configuration_versions

    private final ControlPlaneAuditRecordRepository auditRecordRepository;
    // reads audit logs for the tenant (used in getAuditRecords)

    private final TenantContext tenantContext;
    // resolves the caller's active Organization from the JWT

    private final AuditService auditService;
    // records audit entries for every route mutation

    private final ObjectMapper objectMapper;
    // Jackson helper that converts RouteResponse DTO into a JSON string for version snapshots

    private final GatewayConfigurationEventService configurationEventService;
    // to publish kafka events

    public RouteService(ApiRouteRepository apiRouteRepository,
                        RouteConfigurationVersionRepository versionRepository,
                        ControlPlaneAuditRecordRepository auditRecordRepository,
                        TenantContext tenantContext,
                        AuditService auditService,
                        ObjectMapper objectMapper,
                        GatewayConfigurationEventService configurationEventService) {

        this.apiRouteRepository = apiRouteRepository;
        this.versionRepository = versionRepository;
        this.auditRecordRepository = auditRecordRepository;
        this.tenantContext = tenantContext;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
        this.configurationEventService = configurationEventService;
    }

    // Most methods below are for TENANT_ADMIN (except findAllActiveForGateway, which is for GATEWAY_SERVICE)

    //-------------------------------------------------//
    // ********** ROUTE CRUD METHODS ********** //
    //-------------------------------------------------//

    // CREATE --> creates a new route for the caller's organization at version 1
    @Transactional
    public RouteResponse create(RouteRequest request) {
        // RouteRequest JSON body holds route settings, allowed HTTP methods, and header rules

        long startedAt = System.nanoTime();

        Organization organization = tenantContext.getOrganization();
        // resolves the caller's active organization from the JWT

        validate(request, organization);
        // validates prefix, URL, HTTP methods, and header rules

        if(apiRouteRepository.existsByOrganizationIdAndRouteId(organization.getId(), request.getRouteId())) {
            // routeId must be unique within the same organization (different orgs can reuse the same routeId)

            throw new ApiException(HttpStatus.CONFLICT, "Route ID already exists for this organization");
        }

        // creating new route object and setting organization entity
        ApiRoute route = new ApiRoute();
        route.setOrganization(organization);
        route.setConfigurationVersion(1L);
        // new routes always start at configuration version 1

        route.setCreatedAt(LocalDateTime.now());
        apply(route, request);
        // copies request fields, normalized methods, and header rules onto the entity

        apiRouteRepository.save(route);

        saveVersion(route, "CREATED");
        // saves version 1 JSON snapshot to route_configuration_versions

        auditService.record(organization, "CREATE_ROUTE",
                "API_ROUTE", route.getRouteId(), startedAt,
                "Route configuration version 1 created");

        configurationEventService.publish("CREATED", organization.getId(),
                route.getRouteId(), route.getConfigurationVersion());
        // publishing local event

        return RouteResponse.from(route);
        // converts the saved entity to a RouteResponse DTO
    }

    // FINDALL --> returns all routes belonging to the caller's organization
    @Transactional(readOnly = true)
    public List<RouteResponse> findAllForTenant() {
        Organization organization = tenantContext.getOrganization();
        return toResponses(apiRouteRepository.findAllByOrganizationId(organization.getId()));
        // fetches all org routes and converts each ApiRoute entity to a RouteResponse DTO
    }

    // FINDBYID --> fetches one route by DB id, only if it belongs to the caller's organization
    @Transactional(readOnly = true)
    public RouteResponse findById(Long id) {
        Organization organization = tenantContext.getOrganization();
        return RouteResponse.from(getOwnedRoute(id, organization.getId()));
        // getOwnedRoute throws 404 if the route doesn't exist or belongs to a different tenant
    }

    // UPDATE --> updates an existing route owned by the caller's organization and saves a new version snapshot
    @Transactional
    public RouteResponse update(Long id, RouteRequest request) {
        long startedAt = System.nanoTime();

        Organization organization = tenantContext.getOrganization();
        ApiRoute route = getOwnedRoute(id, organization.getId());
        // ensures the route exists and belongs to the caller's organization (404 otherwise)

        if(!route.getRouteId().equals(request.getRouteId())) {
            // routeId is immutable because version history and audit logs track the route by routeId

            throw new ApiException(HttpStatus.BAD_REQUEST, "routeId cannot be changed");
        }

        validate(request, organization);

        route.setConfigurationVersion(route.getConfigurationVersion() + 1);
        // increments the version number so every change creates a new immutable snapshot

        apply(route, request);
        // no save() needed: @Transactional dirty checking writes the UPDATE automatically on commit

        saveVersion(route, "UPDATED");

        auditService.record(organization, "UPDATE_ROUTE", "API_ROUTE",
                route.getRouteId(), startedAt, "Route configuration version " +
                        route.getConfigurationVersion() + " created");

        configurationEventService.publish("UPDATED", organization.getId(),
                route.getRouteId(), route.getConfigurationVersion());

        return RouteResponse.from(route);
    }

    // CHANGESTATUS --> activates or deactivates a route without replacing its other settings
    @Transactional
    public RouteResponse changeStatus(Long id, RouteStatusRequest request) {
        long startedAt = System.nanoTime();

        Organization organization = tenantContext.getOrganization();
        ApiRoute route = getOwnedRoute(id, organization.getId());
        route.setActive(request.getActive());
        route.setConfigurationVersion(route.getConfigurationVersion() + 1);
        route.setUpdatedAt(LocalDateTime.now());

        String changeType = request.getActive() ? "ACTIVATED" : "DEACTIVATED";
        // label saved in route_configuration_versions

        String action = request.getActive() ? "ACTIVATE_ROUTE" : "DEACTIVATE_ROUTE";
        // action label saved in control_plane_audit_records

        saveVersion(route, changeType);

        auditService.record(organization, action, "API_ROUTE", route.getRouteId(), startedAt,
                "Route configuration version " + route.getConfigurationVersion() + " created");

        configurationEventService.publish(changeType, organization.getId(),
                route.getRouteId(), route.getConfigurationVersion());

        return RouteResponse.from(route);
    }

    // DELETE --> saves a final DELETED snapshot + audit entry, then removes the route row from api_routes
    @Transactional
    public void delete(Long id) {
        long startedAt = System.nanoTime();

        Organization organization = tenantContext.getOrganization();
        ApiRoute route = getOwnedRoute(id, organization.getId());
        route.setConfigurationVersion(route.getConfigurationVersion() + 1);
        route.setUpdatedAt(LocalDateTime.now());

        saveVersion(route, "DELETED");
        // saved BEFORE deleting so the final route configuration remains in version history

        auditService.record(organization, "DELETE_ROUTE", "API_ROUTE", route.getRouteId(), startedAt,
                "Final configuration saved as version " + route.getConfigurationVersion());
        // recorded BEFORE deleting so routeId and organization are still available

        configurationEventService.publish("DELETED", organization.getId(),
                route.getRouteId(), route.getConfigurationVersion());

        apiRouteRepository.delete(route);
        // hard-deletes the route row (cascade deletes its allowed methods and header rules; version history stays intact)
    }

    // GETVERSIONS --> returns all saved configuration snapshots for a route, newest version first
    @Transactional(readOnly = true)
    public List<RouteVersionResponse> getVersions(String routeId) {
        Organization organization = tenantContext.getOrganization();

        List<RouteVersionResponse> response = new ArrayList<RouteVersionResponse>();
        List<RouteConfigurationVersion> versions = versionRepository
                .findAllByOrganizationIdAndRouteIdOrderByVersionNumberDesc(organization.getId(), routeId);
        // queries by string routeId (not DB id) so snapshots remain readable even after a route is deleted

        for(RouteConfigurationVersion version : versions) {
            response.add(RouteVersionResponse.from(version));
        }
        return response;
    }

    // FINDALLACTIVEFORGATEWAY --> meant for smart-gateway-service (GATEWAY_SERVICE role) to load active routing rules
    @Transactional(readOnly = true)
    public List<RouteResponse> findAllActiveForGateway() {
        return toResponses(apiRouteRepository.findAllByActiveTrueAndOrganizationStatus(OrganizationStatus.ACTIVE));
        // returns only active routes whose owning organization is also ACTIVE (no TenantContext — spans all tenants)
    }

    // GETOWNEDROUTE --> fetches a route only if both id and organizationId match (prevents cross-tenant access)
    private ApiRoute getOwnedRoute(Long id, Long organizationId) {
        return apiRouteRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Route not found"));
    }

    // APPLY --> copies fields from RouteRequest onto an ApiRoute entity (shared by create and update)
    private void apply(ApiRoute route, RouteRequest request) {
        route.setRouteId(request.getRouteId());
        route.setName(request.getName());
        route.setPathPattern(request.getPathPattern());
        route.setTargetBaseUrl(request.getTargetBaseUrl());
        route.setTargetPathPrefix(request.getTargetPathPrefix());
        route.setRequestsPerMinute(request.getRequestsPerMinute());
        route.setResponseTimeoutMs(request.getResponseTimeoutMs());
        route.setIdempotencyEnabled(request.isIdempotencyEnabled());
        route.setActive(request.isActive());
        route.setUpdatedAt(LocalDateTime.now());
        route.setAllowedMethods(normalizeMethods(request.getAllowedMethods()));
        // uppercases and validates each HTTP method before storing

        route.getHeaderRules().clear();
        // removes existing header rules first so updates replace the list cleanly (relies on orphanRemoval = true)

        for(HeaderRuleRequest ruleRequest : request.getHeaderRules()) {
            RouteHeaderRule rule = new RouteHeaderRule();
            rule.setRoute(route);
            // sets the owning side of the relationship so Hibernate populates route_pk

            rule.setDirection(ruleRequest.getDirection().toUpperCase(Locale.ENGLISH));
            rule.setAction(ruleRequest.getAction().toUpperCase(Locale.ENGLISH));
            rule.setHeaderName(ruleRequest.getHeaderName());
            rule.setHeaderValue(ruleRequest.getHeaderValue());
            rule.setCreatedAt(LocalDateTime.now());
            rule.setUpdatedAt(LocalDateTime.now());
            route.getHeaderRules().add(rule);
        }
    }

    //-------------------------------------------------//
    // ********** HELPER METHODS ********** //
    //-------------------------------------------------//

    // VALIDATE --> checks business rules for a route beyond DTO annotations (prefix, URL, HTTP methods, header rules)
    private void validate(RouteRequest request, Organization organization) {

        String tenantPrefix = "/" + organization.getSlug() + "/";
        // every route path must be namespaced under the tenant's slug (e.g., "/foodfast/orders/**")

        if(!request.getPathPattern().startsWith(tenantPrefix)) {
            // prevents one tenant from claiming another tenant's URL prefix

            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "pathPattern must start with the tenant prefix " + tenantPrefix);
        }

        if(!request.getTargetPathPrefix().startsWith("/")) {
            // upstream path prefix must be a valid root-relative path

            throw new ApiException(HttpStatus.BAD_REQUEST, "targetPathPrefix must start with /");
        }

        try {
            URI uri = URI.create(request.getTargetBaseUrl());
            // parses targetBaseUrl; throws IllegalArgumentException if the syntax is invalid

            if(!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme())) {
                // allows only HTTP or HTTPS targets (blocks schemes like file://, ftp://, etc.)

                throw new IllegalArgumentException();
            }
        }
        catch(IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "targetBaseUrl must be a valid HTTP or HTTPS URL");
        }

        normalizeMethods(request.getAllowedMethods());
        // reused here just to verify all HTTP methods are valid (e.g., GET, POST)

        for(HeaderRuleRequest rule : request.getHeaderRules()) {
            String direction = rule.getDirection().toUpperCase(Locale.ENGLISH);
            String action = rule.getAction().toUpperCase(Locale.ENGLISH);
            if(!"REQUEST".equals(direction) && !"RESPONSE".equals(direction)) {
                // header rules can apply only to incoming REQUEST or outgoing RESPONSE headers

                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Header direction must be REQUEST or RESPONSE");
            }
            if(!"ADD".equals(action) && !"REMOVE".equals(action)) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Header action must be ADD or REMOVE");
            }
            if("ADD".equals(action) &&
                    (rule.getHeaderValue() == null || rule.getHeaderValue().trim().isEmpty())) {
                // ADD needs a non-blank value; REMOVE only needs the header name

                throw new ApiException(HttpStatus.BAD_REQUEST, "ADD header rules require headerValue");
            }
        }
    }

    // NORMALIZEMETHODS --> uppercases each method name and verifies it is a valid HTTP method
    private Set<String> normalizeMethods(Set<String> methods) {
        Set<String> normalized = new HashSet<String>();
        for(String method : methods) {
            String value = method.toUpperCase(Locale.ENGLISH);
            // Locale.ENGLISH prevents locale-specific casing bugs (e.g., Turkish 'i' -> 'İ')

            try {
                HttpMethod.valueOf(value);
                // validates against Spring's HTTP methods (throws IllegalArgumentException if invalid)
            }
            catch(IllegalArgumentException exception) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Unsupported HTTP method: " + method);
            }
            normalized.add(value);
        }
        return normalized;
    }

    // SAVEVERSION --> stores an immutable JSON snapshot of the route's state in route_configuration_versions
    private void saveVersion(ApiRoute route, String changeType) {
        RouteConfigurationVersion version = new RouteConfigurationVersion();
        version.setOrganization(route.getOrganization());
        version.setRouteId(route.getRouteId());
        version.setVersionNumber(route.getConfigurationVersion());
        version.setChangeType(changeType);
        // CREATED, UPDATED, ACTIVATED, DEACTIVATED, or DELETED

        version.setConfigurationSnapshot(objectMapper.writeValueAsString(RouteResponse.from(route)));
        // serializes the current RouteResponse DTO into a JSON string for history/rollback reference

        version.setCreatedAt(LocalDateTime.now());
        versionRepository.save(version);
    }

    // TORESPONSES --> helper that converts a list of ApiRoute entities into RouteResponse DTOs
    private List<RouteResponse> toResponses(List<ApiRoute> routes) {
        List<RouteResponse> response = new ArrayList<RouteResponse>();
        for(ApiRoute route : routes) {
            response.add(RouteResponse.from(route));
        }
        return response;
    }

    // GETAUDITRECORDS --> returns all audit log entries for the caller's organization, newest first
    @Transactional(readOnly = true)
    public List<AuditRecordResponse> getAuditRecords() {
        Organization organization = tenantContext.getOrganization();

        List<AuditRecordResponse> response = new ArrayList<AuditRecordResponse>();

        List<ControlPlaneAuditRecord> records = auditRecordRepository
                .findAllByOrganizationIdOrderByCreatedAtDesc(organization.getId());
        // scopes audit records strictly to the caller's organization

        for(ControlPlaneAuditRecord record : records) {
            response.add(AuditRecordResponse.from(record));
        }
        return response;
    }
}

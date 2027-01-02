package in.dhavalrsp.gatekeeper.management.service;

import in.dhavalrsp.gatekeeper.management.event.GatewayConfigurationEventService;
import in.dhavalrsp.gatekeeper.management.repository.ManagementUserRepository;
import in.dhavalrsp.gatekeeper.management.repository.OrganizationRepository;
import in.dhavalrsp.gatekeeper.management.repository.RoleRepository;

import in.dhavalrsp.gatekeeper.management.dto.requestDto.OrganizationRequest;
import in.dhavalrsp.gatekeeper.management.dto.responseDto.OrganizationResponse;
import in.dhavalrsp.gatekeeper.management.dto.requestDto.OrganizationStatusRequest;

import in.dhavalrsp.gatekeeper.management.dto.requestDto.TenantAdminRequest;
import in.dhavalrsp.gatekeeper.management.dto.responseDto.TenantAdminResponse;
import in.dhavalrsp.gatekeeper.management.dto.requestDto.TenantOrganizationRequest;

import in.dhavalrsp.gatekeeper.management.entity.ManagementUser;
import in.dhavalrsp.gatekeeper.management.entity.Organization;
import in.dhavalrsp.gatekeeper.management.entity.OrganizationStatus;
import in.dhavalrsp.gatekeeper.management.entity.Role;

import in.dhavalrsp.gatekeeper.management.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class OrganizationService {

    private final OrganizationRepository organizationRepository;
    // to look into organizations table

    private final ManagementUserRepository managementUserRepository;
    // to look into management_users table

    private final RoleRepository roleRepository;
    // to look into roles table

    private final PasswordEncoder passwordEncoder;
    // hashes tenant admin passwords with BCrypt before saving

    private final TenantContext tenantContext;
    // reads organizationId from the current request's JWT and loads the active Organization from DB

    private final AuditService auditService;
    // auditing every action

    private final GatewayConfigurationEventService configurationEventService;
    // to publish kafka event

    public OrganizationService(OrganizationRepository organizationRepository,
                               ManagementUserRepository managementUserRepository,
                               RoleRepository roleRepository,
                               PasswordEncoder passwordEncoder,
                               TenantContext tenantContext,
                               AuditService auditService,
                               GatewayConfigurationEventService configurationEventService) {

        this.organizationRepository = organizationRepository;
        this.managementUserRepository = managementUserRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.tenantContext = tenantContext;
        this.auditService = auditService;
        this.configurationEventService = configurationEventService;
    }

    //-------------------------------------------------//
    // ********** ORGANIZATION CRUD METHODS ********** //
    //-------------------------------------------------//

    // CREATE --> creating organization
    @Transactional
    public OrganizationResponse create(OrganizationRequest request) {
        // request accepts 2 JSON body fields --> name and slug

        long startedAt = System.nanoTime();
        // captures start time in nanoseconds to calculate durationMs in auditService.record(...)

        checkUnique(request.getName(), request.getSlug(), null);
        // currentId is null because this is a new org (no existing row to exclude)

        // entity object created
        Organization organization = new Organization();

        // setting entity object with the help of request fields and default values
        organization.setName(request.getName());
        organization.setSlug(request.getSlug());
        organization.setStatus(OrganizationStatus.PENDING);
        organization.setCreatedAt(LocalDateTime.now());
        organization.setUpdatedAt(LocalDateTime.now());

        // saving organization entity object into database
        organizationRepository.save(organization);

        // auditing organization entity
        auditService.record(organization, "CREATE_ORGANIZATION", "ORGANIZATION",
                organization.getId().toString(), startedAt,
                "Organization created in PENDING status");

        // returning OrganizationResponse by converting entity object using from()
        return OrganizationResponse.from(organization);
    }

    // FINDALL --> list of all organization
    @Transactional(readOnly = true)
    public List<OrganizationResponse> findAll() {

        // creating response list to store all the result
        List<OrganizationResponse>  response = new ArrayList<OrganizationResponse>();

        for(Organization organization:
                organizationRepository.findAllByStatusNot(OrganizationStatus.DELETED)) {

            // after fetching organization adding into response list
            response.add(OrganizationResponse.from(organization));
        }

        return response;
    }

    // FIND --> getting particular organization using id
    @Transactional(readOnly = true)
    public OrganizationResponse findById(Long id) {

        //getOrganization is helper method that gives organization object
        return OrganizationResponse.from(getOrganization(id));
    }

    // UPDATE --> update using organization id + OrganizationRequest JSON body
    @Transactional
    public OrganizationResponse update(Long id, OrganizationRequest request) {
        // from request body taking name and slug fields only

        long startedAt = System.nanoTime();

        // entity variable storing organization object which fetched from helper method getOrganization
        Organization organization = getOrganization(id);

        // confirmed uniqueness (passes id so keeping this org's own current name/slug is allowed)
        checkUnique(request.getName(), request.getSlug(), id);

        organization.setName(request.getName());
        organization.setSlug(request.getSlug());
        organization.setUpdatedAt(LocalDateTime.now());
        // no save() needed: inside @Transactional, Hibernate automatically detects changes to managed entities and runs UPDATE on commit (dirty checking)

        auditService.record(organization, "UPDATE_ORGANIZATION",
                "ORGANIZATION", id.toString(), startedAt,
                "Organization name and slug updated");

        configurationEventService.publish("ORGANIZATION_UPDATED",
                organization.getId(), null, null);

        return OrganizationResponse.from(organization);
    }

    // CHANGESTATUS --> updating status using organization id + OrganizationStatusRequest JSON body
    @Transactional
    public OrganizationResponse changeStatus(Long id, OrganizationStatusRequest request) {
        // from request body we are getting only status (enum: PENDING, ACTIVE, etc.)

        long startedAt = System.nanoTime();

        // fetched organization object from helper method and stored in org entity variable
        Organization organization = getOrganization(id);

        // cannot set DELETED status
        if(request.getStatus() == OrganizationStatus.DELETED) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Use DELETE to soft-delete an organization");
        }

        // except DELETED, any other status will be set
        organization.setStatus(request.getStatus());
        organization.setUpdatedAt(LocalDateTime.now());

        auditService.record(organization, "CHANGE_ORGANIZATION_STATUS",
                "ORGANIZATION", id.toString(),
                startedAt, "Status changed to " + request.getStatus());

        configurationEventService.publish("ORGANIZATION_" + request.getStatus(),
                organization.getId(), null, null);

        return OrganizationResponse.from(organization);
    }

    // DELETE --> delete organization using id
    @Transactional
    public void delete(Long id) {
        long startedAt = System.nanoTime();

        Organization organization = getOrganization(id); // fetched organization object
        organization.setStatus(OrganizationStatus.DELETED); // soft-delete: marks status DELETED (row stays in DB with deleted_at set)
        organization.setDeletedAt(LocalDateTime.now());
        organization.setUpdatedAt(LocalDateTime.now());

        auditService.record(organization, "DELETE_ORGANIZATION",
                "ORGANIZATION", id.toString(), startedAt,
                "Organization soft-deleted");

        configurationEventService.publish("ORGANIZATION_DELETED",
                organization.getId(), null, null);
    }

    //-------------------------------------------------//
    // ********** TENANT ADMIN CRUD METHODS ********** //
    //-------------------------------------------------//

    // CREATETENANTADMIN --> creating tenant admin using org id + TenantAdminRequest JSON body
    @Transactional
    public TenantAdminResponse createTenantAdmin(Long organizationId, TenantAdminRequest request) {
        // TenantAdminRequest JSON body accepts: username, password, and enabled (defaults to true)

        long startedAt = System.nanoTime();
        Organization organization = getOrganization(organizationId); // fetched organization object from helper method

        if(managementUserRepository.findByOrganizationId(organizationId).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "This organization already has a tenant administrator");
        } // checking in management_users table: this organization should not already have a tenant admin

        if(managementUserRepository.existsByUsername(request.getUsername())) {
            throw new ApiException(HttpStatus.CONFLICT, "Username already exists");
        } // username should be unique across management_users table

        Role role = roleRepository.findByName("TENANT_ADMIN")
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "TENANT_ADMIN role is missing")); // loads the seeded TENANT_ADMIN role from roles table (throws 500 if missing)

        ManagementUser user = new ManagementUser();
        user.setOrganization(organization);
        user.setRole(role);
        user.setUsername(request.getUsername());
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setEnabled(request.isEnabled());
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        managementUserRepository.save(user);

        auditService.record(organization, "CREATE_TENANT_ADMIN",
                "MANAGEMENT_USER", user.getId().toString(),
                startedAt, "Tenant administrator created");

        return TenantAdminResponse.from(user);
    }

    // GETTENANTADMIN --> fetches the single tenant admin belonging to the given organization
    @Transactional(readOnly = true)
    public TenantAdminResponse getTenantAdmin(Long organizationId) {
        return TenantAdminResponse.from(getTenantAdminEntity(organizationId));
    }

    // UPDATETENANTADMIN --> updates tenant admin using org id + TenantAdminRequest JSON body
    @Transactional
    public TenantAdminResponse updateTenantAdmin(Long organizationId, TenantAdminRequest request) {
        // TenantAdminRequest JSON body accepts: username, password, and enabled (defaults to true)

        long startedAt = System.nanoTime();
        ManagementUser user = getTenantAdminEntity(organizationId); // fetched tenantadmin object from given org id

        /*
        if your entered username matches with user's username then if block skips
                because user equals request same then true but ! makes it false
        if your entered username not equals to user's username
                so user equals request becomes false but ! makes it true now check 2nd condition
                the request username [your entered username] should not exist in management user repo
         */
        if(!user.getUsername().equals(request.getUsername())
                && managementUserRepository.existsByUsername(request.getUsername())
        ) {
            throw new ApiException(HttpStatus.CONFLICT, "Username already exists");
        }

        user.setUsername(request.getUsername());
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setEnabled(request.isEnabled());
        user.setUpdatedAt(LocalDateTime.now());

        auditService.record(user.getOrganization(), "UPDATE_TENANT_ADMIN",
                "MANAGEMENT_USER", user.getId().toString(), startedAt,
                "Tenant administrator updated");

        return TenantAdminResponse.from(user);
    }

    @Transactional
    public void deleteTenantAdmin(Long organizationId) {
        long startedAt = System.nanoTime();

        ManagementUser user = getTenantAdminEntity(organizationId); // fetch tenantadmin object using org id

        auditService.record(user.getOrganization(), "DELETE_TENANT_ADMIN",
                "MANAGEMENT_USER", user.getId().toString(), startedAt,
                "Tenant administrator deleted"); // recorded BEFORE delete(user) so the audit log still has the user's ID and organization

        managementUserRepository.delete(user);
    }

    //---------------------------------------------------------------------------------//
    // ********** OWN ORGANIZATION READ/UPDATE METHODS USED BY TENANT ADMIN ********** //
    //---------------------------------------------------------------------------------//

    // resolves the caller's own org from the JWT via TenantContext (no {id} parameter needed)
    @Transactional(readOnly = true)
    public OrganizationResponse getOwnOrganization() {
        return OrganizationResponse.from(tenantContext.getOrganization());
    }

    // updates only the caller's own org name (resolved from the JWT via TenantContext)
    @Transactional
    public OrganizationResponse updateOwnOrganization(TenantOrganizationRequest request) {
        long startedAt = System.nanoTime();

        Organization organization = tenantContext.getOrganization();

        if(!organization.getName().equalsIgnoreCase(request.getName())
                && organizationRepository.existsByNameIgnoreCase(request.getName())) {
            throw new ApiException(HttpStatus.CONFLICT, "Organization name already exists");
        }

        organization.setName(request.getName());
        organization.setUpdatedAt(LocalDateTime.now());

        auditService.record(organization, "UPDATE_OWN_ORGANIZATION",
                "ORGANIZATION", organization.getId().toString(), startedAt,
                "Tenant updated its organization name");

        return OrganizationResponse.from(organization);
    }

    //--------------------------------------//
    // ********** HELPER METHODS ********** //
    //--------------------------------------//

    // getOrganization - gives organization object by org id
    private Organization getOrganization(Long id) {
        return organizationRepository.findByIdAndStatusNot(id, OrganizationStatus.DELETED)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Organization not found"));
    }

    // getTenantAdminEntity - gives management user object by org id
    private ManagementUser getTenantAdminEntity(Long organizationId) {
        getOrganization(organizationId); // called first to verify the org exists and isn't DELETED (throws 404 before querying users)
        return managementUserRepository.findByOrganizationId(organizationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Tenant administrator not found"));
    }

    // checkUnique - validates uniqueness of organization name and slug
    // currentId is null on create (any match = conflict), non-null on update (allows keeping the org's own current name/slug)
    private void checkUnique(String name, String slug, Long currentId) {
        if(organizationRepository.existsByNameIgnoreCase(name)) {
            Organization current = currentId == null ?
                    null : organizationRepository.findById(currentId).orElse(null);

            if(current == null || !current.getName().equalsIgnoreCase(name)) {
                throw new ApiException(HttpStatus.CONFLICT, "Organization name already exists");
            }
        }

        if(organizationRepository.existsBySlugIgnoreCase(slug)) {
            Organization current = currentId == null ?
                    null : organizationRepository.findById(currentId).orElse(null);

            if(current == null || !current.getSlug().equalsIgnoreCase(slug)) {
                throw new ApiException(HttpStatus.CONFLICT, "Organization slug already exists");
            }
        }
    }
}
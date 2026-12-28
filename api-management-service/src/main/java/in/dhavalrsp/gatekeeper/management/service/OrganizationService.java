package in.dhavalrsp.gatekeeper.management.service;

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
    private final ManagementUserRepository managementUserRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final TenantContext tenantContext;
    private final AuditService auditService;

    public OrganizationService(OrganizationRepository organizationRepository,
                               ManagementUserRepository managementUserRepository,
                               RoleRepository roleRepository,
                               PasswordEncoder passwordEncoder,
                               TenantContext tenantContext,
                               AuditService auditService) {

        this.organizationRepository = organizationRepository;
        this.managementUserRepository = managementUserRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.tenantContext = tenantContext;
        this.auditService = auditService;
    }

    //-------------------------------------------------//
    // ********** ORGANIZATION CRUD METHODS ********** //
    //-------------------------------------------------//

    // CREATE --> creating organization
    @Transactional
    public OrganizationResponse create(OrganizationRequest request) {
        // request accepts only 2 prams --> name and slug

        long startedAt = System.nanoTime();

        checkUnique(request.getName(), request.getSlug(), null);

        // entity object created
        Organization organization = new Organization();

        // setting entity object with the help of request params and other valuse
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

        // returing organizationresponse by converting entity object using from method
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

    // UPDATE --> update using organization id + org request parms
    @Transactional
    public OrganizationResponse update(Long id, OrganizationRequest request) {
        // from request object taking name and slug params only

        long startedAt = System.nanoTime();

        // entity variable storing organization object which fetched from helper method getOrganization
        Organization organization = getOrganization(id);

        // confirmed uniquness
        checkUnique(request.getName(), request.getSlug(), id);

        organization.setName(request.getName());
        organization.setSlug(request.getSlug());
        organization.setUpdatedAt(LocalDateTime.now());

        auditService.record(organization, "UPDATE_ORGANIZATION",
                "ORGANIZATION", id.toString(), startedAt,
                "Organization name and slug updated");

        return OrganizationResponse.from(organization);
    }

    // CHANGESTATUS --> updating status using organization id + request parms
    @Transactional
    public OrganizationResponse changeStatus(Long id, OrganizationStatusRequest request) {
        // from request we are getting only status that is enum [PENDING, ACTIVE like enum]

        long startedAt = System.nanoTime();

        // fetched organization object from helper method and stored in org entity variable
        Organization organization = getOrganization(id);

        // cannot set DELETED status
        if(request.getStatus() == OrganizationStatus.DELETED) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Use DELETE to soft-delete an organization");
        }

        // Except DELETE any other status will be setted
        organization.setStatus(request.getStatus());
        organization.setUpdatedAt(LocalDateTime.now());

        auditService.record(organization, "CHANGE_ORGANIZATION_STATUS",
                "ORGANIZATION", id.toString(),
                startedAt, "Status changed to " + request.getStatus());

        return OrganizationResponse.from(organization);
    }

    // DELETE --> delete organization using id
    @Transactional
    public void delete(Long id) {
        long startedAt = System.nanoTime();

        Organization organization = getOrganization(id); // fetched organization object
        organization.setStatus(OrganizationStatus.DELETED); // applied delete method
        organization.setDeletedAt(LocalDateTime.now());
        organization.setUpdatedAt(LocalDateTime.now());

        auditService.record(organization, "DELETE_ORGANIZATION",
                "ORGANIZATION", id.toString(), startedAt,
                "Organization soft-deleted");
    }

    //-------------------------------------------------//
    // ********** TENANT ADMIN CRUD METHODS ********** //
    //-------------------------------------------------//

    // CREATETENANTADMIN --> creating tenant admin using org id + tenant admin request parms
    @Transactional
    public TenantAdminResponse createTenantAdmin(Long organizationId, TenantAdminRequest request) {
        // TenantAdminRequest request params takes name and password only

        long startedAt = System.nanoTime();
        Organization organization = getOrganization(organizationId); // fetched organization object from helper method

        if(managementUserRepository.findByOrganizationId(organizationId).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "This organization already has a tenant administrator");
        } // checking in managementuser repo that is management_user table it should not have current org id

        if(managementUserRepository.existsByUsername(request.getUsername())) {
            throw new ApiException(HttpStatus.CONFLICT, "Username already exists");
        } // username should be unique checking in managementuserrepo that is management_user table

        Role role = roleRepository.findByName("TENANT_ADMIN")
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "TENANT_ADMIN role is missing"));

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

    @Transactional(readOnly = true)
    public TenantAdminResponse getTenantAdmin(Long organizationId) {
        return TenantAdminResponse.from(getTenantAdminEntity(organizationId));
    }

    @Transactional
    public TenantAdminResponse updateTenantAdmin(Long organizationId, TenantAdminRequest request) {
        // TenantAdminRequest object takes name and password only
        // we are taking org id , username, password as input

        long startedAt = System.nanoTime();
        ManagementUser user = getTenantAdminEntity(organizationId); // fetched tenantadmin object from given org id

        /*
        if your entered username matches with user's username then if block skips
                because user equals request same then true but ! makes it false
        if your entered username not equals to user's username
                so user equals request becomes false but ! makes it true now check 2nd condition
                the request username [your entered username] should not exist in managemet user repo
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
                "Tenant administrator deleted");

        managementUserRepository.delete(user);
    }

    //--------------------------------------------------------------------------//
    // ********** OWN ORGANIZATION CRUD METHODS USED BY TENANT ADMIN ********** //
    //--------------------------------------------------------------------------//

    @Transactional(readOnly = true)
    public OrganizationResponse getOwnOrganization() {
        return OrganizationResponse.from(tenantContext.getOrganization());
    }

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
        getOrganization(organizationId);
        return managementUserRepository.findByOrganizationId(organizationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Tenant administrator not found"));
    }

    // checkUnique - validating uniquness of organization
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

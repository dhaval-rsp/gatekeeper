package in.dhavalrsp.gatekeeper.management.service;

import in.dhavalrsp.gatekeeper.management.entity.ControlPlaneAuditRecord;
import in.dhavalrsp.gatekeeper.management.entity.Organization;
import in.dhavalrsp.gatekeeper.management.repository.ControlPlaneAuditRecordRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;

@Service
public class AuditService {

    // constructor injection of repository layer to call save
    private final ControlPlaneAuditRecordRepository auditRecordRepository;

    public AuditService(ControlPlaneAuditRecordRepository auditRecordRepository) {
        this.auditRecordRepository = auditRecordRepository;
    }

    public void record(Organization organization,
                       String action,
                       String resourceType,
                       String resourceId,
                       long startedAt,
                       String details

                       // organization: the tenant organization affected (stored as organization_id).
                       // action: what happened (e.g., "CREATE_ORGANIZATION", "UPDATE_ROUTE").
                       // resourceType / resourceId: which entity type and ID changed (e.g., "API_ROUTE" / "orders-api").
                       // startedAt: System.nanoTime() captured at the start of the caller method to measure execution time.
                       // details: short human-readable summary of the change.

                        ) {

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        String actor = authentication == null ? "system" : authentication.getName();
        // uses authentication.getName() (the JWT username set in SecurityConfig's jwtAuthenticationConverter),
        // or falls back to "system" if there is no active login.

        ControlPlaneAuditRecord record = new ControlPlaneAuditRecord();
        // creating entity object to set every value

        record.setOrganization(organization);
        // from input body

        record.setActor(actor);
        // created using authentication.getName

        record.setAction(action);
        // from input body

        record.setResourceType(resourceType);
        // from input body

        record.setResourceId(resourceId);
        // from input body

        record.setCorrelationId(getCorrelationId());
        // copies the X-Correlation-ID request header (if sent) so logs can be traced across microservices.

        record.setDurationMs((System.nanoTime() - startedAt) / 1000000);

        record.setResult("SUCCESS");
        // records "SUCCESS" because callers invoke record(...) only after the operation completes; if a @Transactional method rolls back later, this audit row rolls back too.

        record.setDetails(details);
        // from input body

        record.setCreatedAt(LocalDateTime.now());
        // setting current time

        auditRecordRepository.save(record);
    }

    private String getCorrelationId() {
        if(!(RequestContextHolder.getRequestAttributes()
                // gives Spring's request details for the current thread (without needing to pass HttpServletRequest through every service method).
                instanceof ServletRequestAttributes
                // safety check: if record(...) is ever called outside an HTTP request (e.g., background job or test), there is no servlet request, so return null instead of crashing.
        )) {
            return null;
        }

        HttpServletRequest request =
                ((ServletRequestAttributes) RequestContextHolder.getRequestAttributes()).getRequest();
        // casts the attributes and retrieves the current HttpServletRequest object.
        return request.getHeader("X-Correlation-ID");
    }
}

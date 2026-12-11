package in.dhavalrsp.gatekeeper.management.repository;

import in.dhavalrsp.gatekeeper.management.entity.Organization;
import in.dhavalrsp.gatekeeper.management.entity.OrganizationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OrganizationRepository extends JpaRepository<Organization, Long> {

    boolean existByNameIgnoreCase(String name);

    boolean existBySlugIgnoreCase(String slug);

    List<Organization> findAllByStatusNot(OrganizationStatus status);

    Optional<Organization> findByIdAndStatusNot(Long id, OrganizationStatus status);
}

package kr.go.easy.contract.domain.tenant;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WorkplaceRepository extends JpaRepository<Workplace, UUID> {
    List<Workplace> findByTenantIdOrderByCreatedAtDesc(String tenantId);
}

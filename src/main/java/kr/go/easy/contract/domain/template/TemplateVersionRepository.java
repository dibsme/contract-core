package kr.go.easy.contract.domain.template;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface TemplateVersionRepository extends JpaRepository<TemplateVersion, UUID> {
    Optional<TemplateVersion> findFirstByTenantIdAndContractTypeAndActiveTrueOrderByVersionNoDesc(
            String tenantId, String contractType);
}

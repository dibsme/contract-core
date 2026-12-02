package kr.go.easy.contract.domain.contract;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ContractRepository extends JpaRepository<Contract, UUID> {
    Optional<Contract> findByContractIdAndTenantId(UUID contractId, String tenantId);

    default Optional<Contract> findByIdAndTenantId(UUID id, String tenantId) {
        return findByContractIdAndTenantId(id, tenantId);
    }

    Optional<Contract> findByModusignDocumentId(String modusignDocumentId);

    List<Contract> findByTenantIdOrderByCreatedAtDesc(String tenantId);
}

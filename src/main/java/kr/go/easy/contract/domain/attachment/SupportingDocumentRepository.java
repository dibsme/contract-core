package kr.go.easy.contract.domain.attachment;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SupportingDocumentRepository extends JpaRepository<SupportingDocument, UUID> {
    boolean existsByContractId(UUID contractId);

    List<SupportingDocument> findByContractIdOrderByCreatedAtAsc(UUID contractId);
}

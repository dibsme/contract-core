package kr.go.easy.contract.domain.delivery;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ArtifactRepository extends JpaRepository<Artifact, UUID> {
    Optional<Artifact> findByContractIdAndKind(UUID contractId, String kind);

    List<Artifact> findByContractId(UUID contractId);
}

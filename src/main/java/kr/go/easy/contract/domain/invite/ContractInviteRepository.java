package kr.go.easy.contract.domain.invite;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ContractInviteRepository extends JpaRepository<ContractInvite, UUID> {
    Optional<ContractInvite> findByTokenHash(String tokenHash);
}

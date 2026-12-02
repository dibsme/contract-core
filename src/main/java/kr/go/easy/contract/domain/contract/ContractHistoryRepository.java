package kr.go.easy.contract.domain.contract;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ContractHistoryRepository extends JpaRepository<ContractHistory, Long> {
    List<ContractHistory> findByContractIdOrderByHistoryIdAsc(UUID contractId);
}

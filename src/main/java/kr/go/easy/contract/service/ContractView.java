package kr.go.easy.contract.service;

import kr.go.easy.contract.domain.contract.ContractStatus;

import java.util.UUID;

public record ContractView(
        UUID contractId,
        ContractStatus status,
        Long version,
        String rejectReason,
        String modusignDocumentId,
        UUID deliveryId
) {
    public ContractView(UUID contractId, ContractStatus status, Long version, String rejectReason, String modusignDocumentId) {
        this(contractId, status, version, rejectReason, modusignDocumentId, null);
    }
}

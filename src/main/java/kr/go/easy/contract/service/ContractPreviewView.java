package kr.go.easy.contract.service;

import kr.go.easy.contract.domain.contract.ContractStatus;
import kr.go.easy.contract.domain.contract.SigningStatus;

import java.util.UUID;

public record ContractPreviewView(
        UUID contractId,
        String contractType,
        String title,
        ContractStatus status,
        String employerName,
        SigningStatus employerSigningStatus,
        String workerName,
        SigningStatus workerSigningStatus,
        String contractDataJson,
        String rejectReason,
        UUID deliveryId,
        String deliveryStatus
) {
}

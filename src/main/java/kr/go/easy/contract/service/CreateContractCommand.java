package kr.go.easy.contract.service;

public record CreateContractCommand(
        String contractType,
        String title,
        String contractDataJson,
        String externalReferenceId,
        String employerName,
        String employerPhone,
        String workerName,
        String workerPhone
) {
}

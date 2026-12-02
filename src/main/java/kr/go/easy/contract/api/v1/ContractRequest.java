package kr.go.easy.contract.api.v1;

import jakarta.validation.constraints.NotBlank;

public record ContractRequest(
        @NotBlank String contractType,
        @NotBlank String title,
        @NotBlank String contractDataJson,
        String externalReferenceId,
        @NotBlank String employerName,
        @NotBlank String employerPhone,
        @NotBlank String workerName,
        @NotBlank String workerPhone,
        Long expectedVersion
) {
}

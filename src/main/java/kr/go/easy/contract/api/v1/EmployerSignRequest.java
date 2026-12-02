package kr.go.easy.contract.api.v1;

import jakarta.validation.constraints.NotBlank;

public record EmployerSignRequest(
        @NotBlank String signatureData
) {
}

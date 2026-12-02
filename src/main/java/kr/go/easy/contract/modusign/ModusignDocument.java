package kr.go.easy.contract.modusign;

import java.util.List;

public record ModusignDocument(
        String documentId,
        String status,
        String abortMessage,
        List<ProviderParticipant> participants
) {
    public record ProviderParticipant(String providerParticipantId, String role, String status) {
    }
}

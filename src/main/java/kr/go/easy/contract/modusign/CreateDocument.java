package kr.go.easy.contract.modusign;

import java.util.List;
import java.util.Map;

public record CreateDocument(
        String idempotencyKey,
        String templateId,
        String title,
        List<ParticipantBind> participants,
        Map<String, String> requesterInputs
) {
    public record ParticipantBind(
            String role,
            int signingOrder,
            String name,
            String phone,
            boolean alreadySigned,
            String signatureData
    ) {
        public ParticipantBind(String role, int signingOrder, String name, String phone, boolean alreadySigned) {
            this(role, signingOrder, name, phone, alreadySigned, null);
        }
    }
}

package kr.go.easy.contract.modusign;

import java.util.List;

public interface ModusignClient {
    ModusignDocument create(CreateDocument command);

    ModusignDocument get(String documentId);

    String signingUrl(String documentId, String providerParticipantId);

    List<ParticipantField> participantFields(String documentId);

    byte[] download(String documentId, String artifactKind);

    void cancel(String documentId);
}

package kr.go.easy.contract.modusign;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static java.nio.charset.StandardCharsets.UTF_8;

@Component
@ConditionalOnProperty(name = "contract.modusign.mode", havingValue = "memory", matchIfMissing = true)
public class InMemoryModusignClient implements ModusignClient {

    private final Map<String, Stored> documents = new ConcurrentHashMap<>();
    private final Map<String, String> idempotency = new ConcurrentHashMap<>();
    private final AtomicInteger createCalls = new AtomicInteger();
    private volatile boolean failNextDownload;
    private volatile String lastTemplateId;
    private volatile CreateDocument lastCreateCommand;

    @Override
    public ModusignDocument create(CreateDocument command) {
        String existing = idempotency.get(command.idempotencyKey());
        if (existing != null) {
            return documents.get(existing).toDocument();
        }
        createCalls.incrementAndGet();
        this.lastTemplateId = command.templateId();
        this.lastCreateCommand = command;
        String documentId = "doc-" + command.idempotencyKey();
        CreateDocument.ParticipantBind employer = command.participants().get(0);
        Stored stored = new Stored(
                documentId,
                "ON_GOING",
                null,
                List.of(
                        new ModusignDocument.ProviderParticipant("p-employer", "EMPLOYER",
                                employer.alreadySigned() ? "SIGNED" : "READY"),
                        new ModusignDocument.ProviderParticipant("p-worker", "WORKER", "READY")
                ),
                new ArrayList<>()
        );
        documents.put(documentId, stored);
        idempotency.put(command.idempotencyKey(), documentId);
        return stored.toDocument();
    }

    @Override
    public ModusignDocument get(String documentId) {
        Stored stored = documents.get(documentId);
        if (stored == null) {
            throw new IllegalStateException("unknown modusign document " + documentId);
        }
        return stored.toDocument();
    }

    @Override
    public String signingUrl(String documentId, String providerParticipantId) {
        get(documentId);
        return "https://modusign.local/embedded/" + documentId + "/" + providerParticipantId;
    }

    @Override
    public List<ParticipantField> participantFields(String documentId) {
        Stored stored = documents.get(documentId);
        if (stored == null) {
            return List.of();
        }
        return List.copyOf(stored.fields);
    }

    @Override
    public byte[] download(String documentId, String artifactKind) {
        if (failNextDownload) {
            failNextDownload = false;
            throw new IllegalStateException("simulated download failure");
        }
        get(documentId);
        if ("AUDIT".equalsIgnoreCase(artifactKind)) {
            return ("%PDF-1.4\naudit-trail-" + documentId).getBytes(UTF_8);
        }
        return ("%PDF-1.4\nfinal-pdf-" + documentId).getBytes(UTF_8);
    }

    @Override
    public void cancel(String documentId) {
        Stored stored = documents.get(documentId);
        if (stored != null) {
            stored.status = "ABORTED";
            stored.abortMessage = "CANCELED_BY_REQUESTER";
        }
    }

    public void completeWorker(String documentId, String address, String addressDetail) {
        Stored stored = documents.get(documentId);
        if (stored == null) {
            throw new IllegalStateException("unknown modusign document " + documentId);
        }
        stored.status = "COMPLETED";
        stored.fields.clear();
        if (address != null) {
            stored.fields.add(new ParticipantField("workerAddress", address));
        }
        if (addressDetail != null) {
            stored.fields.add(new ParticipantField("workerAddressDetail", addressDetail));
        }
        stored.participants = List.of(
                new ModusignDocument.ProviderParticipant("p-employer", "EMPLOYER", "SIGNED"),
                new ModusignDocument.ProviderParticipant("p-worker", "WORKER", "SIGNED")
        );
    }

    public void reject(String documentId, String abortMessage) {
        Stored stored = documents.get(documentId);
        if (stored == null) {
            throw new IllegalStateException("unknown modusign document " + documentId);
        }
        stored.status = "ABORTED";
        stored.abortMessage = abortMessage;
    }

    public void failNextDownload() {
        this.failNextDownload = true;
    }

    public int createCalls() {
        return createCalls.get();
    }

    public String lastTemplateId() {
        return lastTemplateId;
    }

    public CreateDocument lastCreateCommand() {
        return lastCreateCommand;
    }

    private static final class Stored {
        final String documentId;
        volatile String status;
        volatile String abortMessage;
        volatile List<ModusignDocument.ProviderParticipant> participants;
        final List<ParticipantField> fields;

        Stored(String documentId, String status, String abortMessage,
               List<ModusignDocument.ProviderParticipant> participants, List<ParticipantField> fields) {
            this.documentId = documentId;
            this.status = status;
            this.abortMessage = abortMessage;
            this.participants = participants;
            this.fields = fields;
        }

        ModusignDocument toDocument() {
            return new ModusignDocument(documentId, status, abortMessage, participants);
        }
    }
}

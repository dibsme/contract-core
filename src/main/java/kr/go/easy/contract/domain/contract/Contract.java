package kr.go.easy.contract.domain.contract;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "contract")
@Getter
@NoArgsConstructor
public class Contract {

    @Id
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "contract_id", length = 36)
    private UUID contractId;

    @Column(name = "tenant_id", nullable = false, length = 50)
    private String tenantId;

    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "workplace_id", length = 36)
    private UUID workplaceId;

    @Column(name = "contract_type", nullable = false, length = 20)
    private String contractType;

    @Column(nullable = false, length = 200)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ContractStatus status;

    @Column(name = "modusign_document_id", length = 100)
    private String modusignDocumentId;

    @Column(name = "dispatch_idempotency_key", length = 100)
    private String dispatchIdempotencyKey;

    @Lob
    @Column(name = "contract_data_json", nullable = false)
    private String contractDataJson;

    @Column(name = "reject_reason", length = 1000)
    private String rejectReason;

    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "source_contract_id", length = 36)
    private UUID sourceContractId;

    @Column(name = "external_reference_id", length = 100)
    private String externalReferenceId;

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(fetch = FetchType.EAGER, cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "contract_id", nullable = false)
    @OrderBy("signingOrder ASC")
    private List<ContractParticipant> participants = new ArrayList<>();

    public static Contract draft(String tenantId, String contractType, String title, String contractDataJson) {
        Contract contract = new Contract();
        contract.contractId = UUID.randomUUID();
        contract.tenantId = tenantId;
        contract.contractType = contractType;
        contract.title = title;
        contract.status = ContractStatus.DRAFT;
        contract.contractDataJson = contractDataJson;
        Instant now = Instant.now();
        contract.createdAt = now;
        contract.updatedAt = now;
        return contract;
    }

    public void assignExternalReference(String externalReferenceId) {
        this.externalReferenceId = externalReferenceId;
    }

    public void assignWorkplace(UUID workplaceId) {
        this.workplaceId = workplaceId;
    }

    public void copiedFrom(UUID sourceContractId) {
        this.sourceContractId = sourceContractId;
    }

    public void addParticipant(ParticipantRole role, int signingOrder, String name, String phoneNumber) {
        this.participants.add(new ContractParticipant(role, signingOrder, name, phoneNumber));
    }

    public ContractParticipant participant(ParticipantRole role) {
        return this.participants.stream()
                .filter(p -> p.getRole() == role)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("missing participant " + role));
    }

    public void replaceDraft(String contractType, String title, String contractDataJson, String externalReferenceId,
                             String employerName, String employerPhone, String workerName, String workerPhone) {
        this.contractType = contractType;
        this.title = title;
        this.contractDataJson = contractDataJson;
        this.externalReferenceId = externalReferenceId;
        participant(ParticipantRole.EMPLOYER).updateContact(employerName, employerPhone);
        participant(ParticipantRole.WORKER).updateContact(workerName, workerPhone);
        this.updatedAt = Instant.now();
    }

    public void markEmployerSigned(Instant signedAt, String signatureData) {
        participant(ParticipantRole.EMPLOYER).markSigned(signedAt, signatureData);
        this.updatedAt = Instant.now();
    }

    public void markDispatching(String idempotencyKey) {
        this.status = ContractStatus.DISPATCHING;
        this.dispatchIdempotencyKey = idempotencyKey;
        this.updatedAt = Instant.now();
    }

    public void markWaitingWorker(String documentId, String employerProviderId, String workerProviderId) {
        this.status = ContractStatus.WAITING_WORKER;
        this.modusignDocumentId = documentId;
        participant(ParticipantRole.EMPLOYER).assignProviderId(employerProviderId);
        participant(ParticipantRole.WORKER).assignProviderId(workerProviderId);
        this.updatedAt = Instant.now();
    }

    public void revertToDraft() {
        this.status = ContractStatus.DRAFT;
        this.updatedAt = Instant.now();
    }

    public void completeWorker(String encryptedAddress, String encryptedDetail, Instant signedAt) {
        this.status = ContractStatus.COMPLETED;
        participant(ParticipantRole.WORKER).complete(encryptedAddress, encryptedDetail, signedAt);
        this.updatedAt = Instant.now();
    }

    public void reject(String reason) {
        this.status = ContractStatus.REJECTED;
        this.rejectReason = reason;
        participant(ParticipantRole.WORKER).markRejected();
        this.updatedAt = Instant.now();
    }

    public void cancel() {
        this.status = ContractStatus.CANCELED;
        this.updatedAt = Instant.now();
    }
}

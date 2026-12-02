package kr.go.easy.contract.domain.contract;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "contract_participant")
@Getter
@NoArgsConstructor
public class ContractParticipant {

    @Id
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "participant_id", length = 36)
    private UUID participantId;

    @Column(name = "signing_order", nullable = false)
    private int signingOrder;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ParticipantRole role;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "phone_number", nullable = false, length = 30)
    private String phoneNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "signing_status", nullable = false, length = 30)
    private SigningStatus signingStatus;

    @Column(name = "provider_participant_id", length = 100)
    private String providerParticipantId;

    @Lob
    @Column(name = "signature_data")
    private String signatureData;

    @Column(name = "extracted_address", length = 500)
    private String extractedAddress;

    @Column(name = "extracted_address_detail", length = 500)
    private String extractedAddressDetail;

    @Column(name = "signed_at")
    private Instant signedAt;

    public ContractParticipant(ParticipantRole role, int signingOrder, String name, String phoneNumber) {
        this.participantId = UUID.randomUUID();
        this.role = role;
        this.signingOrder = signingOrder;
        this.name = name;
        this.phoneNumber = phoneNumber;
        this.signingStatus = SigningStatus.WAITING;
    }

    public void updateContact(String name, String phoneNumber) {
        this.name = name;
        this.phoneNumber = phoneNumber;
    }

    public void markSigned(Instant signedAt, String signatureData) {
        this.signingStatus = SigningStatus.SIGNED;
        this.signedAt = signedAt;
        this.signatureData = signatureData;
    }

    public void assignProviderId(String providerParticipantId) {
        this.providerParticipantId = providerParticipantId;
    }

    public void complete(String encryptedAddress, String encryptedDetail, Instant signedAt) {
        this.signingStatus = SigningStatus.SIGNED;
        this.extractedAddress = encryptedAddress;
        this.extractedAddressDetail = encryptedDetail;
        this.signedAt = signedAt;
    }

    public void markRejected() {
        this.signingStatus = SigningStatus.REJECTED;
    }
}

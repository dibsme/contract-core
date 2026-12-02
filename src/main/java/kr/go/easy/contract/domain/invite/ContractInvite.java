package kr.go.easy.contract.domain.invite;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "contract_invite")
@Getter
@NoArgsConstructor
public class ContractInvite {

    @Id
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "invite_id", length = 36)
    private UUID inviteId;

    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "contract_id", nullable = false, length = 36)
    private UUID contractId;

    @Column(nullable = false, length = 20)
    private String purpose;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(name = "otp_hash", length = 64)
    private String otpHash;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public ContractInvite(UUID contractId, String purpose, String tokenHash, Instant expiresAt) {
        this.inviteId = UUID.randomUUID();
        this.contractId = contractId;
        this.purpose = purpose;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
        this.createdAt = Instant.now();
    }

    public void assignOtpHash(String otpHash) {
        this.otpHash = otpHash;
    }

    public void markVerified(Instant at) {
        this.verifiedAt = at;
    }

    public void markUsed(Instant at) {
        this.usedAt = at;
    }
}

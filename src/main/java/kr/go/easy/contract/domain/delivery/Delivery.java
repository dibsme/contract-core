package kr.go.easy.contract.domain.delivery;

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
@Table(name = "delivery")
@Getter
@NoArgsConstructor
public class Delivery {

    @Id
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "delivery_id", length = 36)
    private UUID deliveryId;

    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "contract_id", nullable = false, length = 36)
    private UUID contractId;

    @Column(nullable = false, length = 30)
    private String status;

    @Column(name = "notified_at")
    private Instant notifiedAt;

    @Column(name = "received_at")
    private Instant receivedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public Delivery(UUID contractId) {
        this.deliveryId = UUID.randomUUID();
        this.contractId = contractId;
        this.status = "PENDING";
        this.createdAt = Instant.now();
    }

    public void markNotified(Instant at) {
        if (this.notifiedAt == null) {
            this.notifiedAt = at;
        }
        if ("PENDING".equals(this.status)) {
            this.status = "NOTIFIED";
        }
    }

    public void confirmReceipt(Instant at) {
        if (this.receivedAt == null) {
            this.receivedAt = at;
        }
        this.status = "RECEIVED";
    }
}

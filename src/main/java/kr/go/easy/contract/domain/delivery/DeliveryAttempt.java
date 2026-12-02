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
@Table(name = "delivery_attempt")
@Getter
@NoArgsConstructor
public class DeliveryAttempt {

    @Id
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "attempt_id", length = 36)
    private UUID attemptId;

    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "delivery_id", nullable = false, length = 36)
    private UUID deliveryId;

    @Column(nullable = false, length = 30)
    private String channel;

    @Column(nullable = false, length = 30)
    private String outcome;

    @Column(length = 500)
    private String detail;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public DeliveryAttempt(UUID deliveryId, String channel, String outcome, String detail) {
        this.attemptId = UUID.randomUUID();
        this.deliveryId = deliveryId;
        this.channel = channel;
        this.outcome = outcome;
        this.detail = detail;
        this.createdAt = Instant.now();
    }
}

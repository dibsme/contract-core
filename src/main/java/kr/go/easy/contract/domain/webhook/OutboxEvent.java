package kr.go.easy.contract.domain.webhook;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "outbox")
@Getter
@NoArgsConstructor
public class OutboxEvent {

    @Id
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "event_id", length = 36)
    private UUID eventId;

    @Column(name = "tenant_id", nullable = false, length = 50)
    private String tenantId;

    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "contract_id", nullable = false, length = 36)
    private UUID contractId;

    @Column(name = "event_type", nullable = false, length = 50)
    private String eventType;

    @Lob
    @Column(nullable = false)
    private String payload;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public static OutboxEvent create(UUID eventId, String tenantId, UUID contractId, String eventType, String payload, String status) {
        OutboxEvent event = new OutboxEvent();
        event.eventId = eventId;
        event.tenantId = tenantId;
        event.contractId = contractId;
        event.eventType = eventType;
        event.payload = payload;
        event.status = status;
        event.attemptCount = 0;
        Instant now = Instant.now();
        event.nextAttemptAt = now;
        event.createdAt = now;
        return event;
    }

    public void markSent() {
        this.status = "SENT";
    }

    public void recordFailure(Instant now) {
        this.attemptCount += 1;
        this.nextAttemptAt = now.plusSeconds(30L * this.attemptCount);
    }
}

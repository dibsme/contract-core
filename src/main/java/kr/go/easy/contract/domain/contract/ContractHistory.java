package kr.go.easy.contract.domain.contract;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "contract_history")
@Getter
@NoArgsConstructor
public class ContractHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "history_id")
    private Long historyId;

    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "contract_id", nullable = false, length = 36)
    private UUID contractId;

    @Column(name = "event_type", nullable = false, length = 50)
    private String eventType;

    @Column(length = 500)
    private String description;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public static ContractHistory of(UUID contractId, String eventType, String description) {
        ContractHistory history = new ContractHistory();
        history.contractId = contractId;
        history.eventType = eventType;
        history.description = description;
        history.createdAt = Instant.now();
        return history;
    }
}

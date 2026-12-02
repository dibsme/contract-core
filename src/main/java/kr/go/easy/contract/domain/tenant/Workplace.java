package kr.go.easy.contract.domain.tenant;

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
@Table(name = "workplace")
@Getter
@NoArgsConstructor
public class Workplace {

    @Id
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "workplace_id", length = 36)
    private UUID workplaceId;

    @Column(name = "tenant_id", nullable = false, length = 50)
    private String tenantId;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "business_no", length = 20)
    private String businessNo;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public Workplace(String tenantId, String name, String businessNo) {
        this.workplaceId = UUID.randomUUID();
        this.tenantId = tenantId;
        this.name = name;
        this.businessNo = businessNo;
        this.active = true;
        this.createdAt = Instant.now();
    }
}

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
@Table(name = "artifact")
@Getter
@NoArgsConstructor
public class Artifact {

    @Id
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "artifact_id", length = 36)
    private UUID artifactId;

    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "contract_id", nullable = false, length = 36)
    private UUID contractId;

    @Column(nullable = false, length = 30)
    private String kind;

    @Column(nullable = false, length = 64)
    private String sha256;

    @Column(name = "stored_path", nullable = false, length = 500)
    private String storedPath;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public Artifact(UUID contractId, String kind, String sha256, String storedPath) {
        this.artifactId = UUID.randomUUID();
        this.contractId = contractId;
        this.kind = kind;
        this.sha256 = sha256;
        this.storedPath = storedPath;
        this.createdAt = Instant.now();
    }
}

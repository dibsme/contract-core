package kr.go.easy.contract.domain.attachment;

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
@Table(name = "supporting_document")
@Getter
@NoArgsConstructor
public class SupportingDocument {

    @Id
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "document_id", length = 36)
    private UUID documentId;

    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "contract_id", nullable = false, length = 36)
    private UUID contractId;

    @Column(name = "file_name", nullable = false, length = 200)
    private String fileName;

    @Column(name = "stored_path", nullable = false, length = 500)
    private String storedPath;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public SupportingDocument(UUID contractId, String fileName, String storedPath) {
        this.documentId = UUID.randomUUID();
        this.contractId = contractId;
        this.fileName = fileName;
        this.storedPath = storedPath;
        this.createdAt = Instant.now();
    }
}

package kr.go.easy.contract.domain.template;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

@Entity
@Table(name = "template_version")
@Getter
@NoArgsConstructor
public class TemplateVersion {

    @Id
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "template_version_id", length = 36)
    private UUID templateVersionId;

    @Column(name = "tenant_id", nullable = false, length = 50)
    private String tenantId;

    @Column(name = "contract_type", nullable = false, length = 20)
    private String contractType;

    @Column(name = "version_no", nullable = false)
    private int versionNo;

    @Column(name = "modusign_template_id", nullable = false, length = 100)
    private String modusignTemplateId;

    @Column(nullable = false)
    private boolean active;

    public TemplateVersion(String tenantId, String contractType, int versionNo, String modusignTemplateId) {
        this.templateVersionId = UUID.randomUUID();
        this.tenantId = tenantId;
        this.contractType = contractType;
        this.versionNo = versionNo;
        this.modusignTemplateId = modusignTemplateId;
        this.active = true;
    }
}

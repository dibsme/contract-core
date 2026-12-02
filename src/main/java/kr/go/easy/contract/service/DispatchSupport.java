package kr.go.easy.contract.service;

import kr.go.easy.contract.domain.attachment.SupportingDocument;
import kr.go.easy.contract.domain.attachment.SupportingDocumentRepository;
import kr.go.easy.contract.domain.contract.Contract;
import kr.go.easy.contract.domain.template.TemplateVersion;
import kr.go.easy.contract.domain.template.TemplateVersionRepository;
import kr.go.easy.contract.global.web.ConflictException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

@Service
public class DispatchSupport {

    private final TemplateVersionRepository templates;
    private final SupportingDocumentRepository documents;
    private final String defaultTemplateId;
    private final Path storageDir;

    public DispatchSupport(TemplateVersionRepository templates,
                           SupportingDocumentRepository documents,
                           @Value("${contract.modusign.template-id}") String defaultTemplateId,
                           @Value("${contract.storage.dir:${java.io.tmpdir}/contract-core-storage}") String storageDir) {
        this.templates = templates;
        this.documents = documents;
        this.defaultTemplateId = defaultTemplateId;
        this.storageDir = Path.of(storageDir);
    }

    public String templateId(Contract contract) {
        return templates.findFirstByTenantIdAndContractTypeAndActiveTrueOrderByVersionNoDesc(
                        contract.getTenantId(), contract.getContractType())
                .map(TemplateVersion::getModusignTemplateId)
                .orElse(defaultTemplateId);
    }

    public void requireYouthAttachment(Contract contract) {
        if (!"03".equals(contract.getContractType())) {
            return;
        }
        boolean guardianLater = contract.getContractDataJson() != null
                && contract.getContractDataJson().contains("\"attachmentMode\":\"guardian-later\"");
        if (!guardianLater && !documents.existsByContractId(contract.getContractId())) {
            throw new ConflictException("youth contract requires guardian attachment");
        }
    }

    public SupportingDocument store(UUID contractId, String fileName, byte[] bytes) {
        String safeName = (fileName == null || fileName.isBlank()) ? "attachment.bin" : Path.of(fileName).getFileName().toString();
        Path dir = storageDir.resolve(contractId.toString()).resolve("attachments");
        try {
            Files.createDirectories(dir);
            Path path = dir.resolve(UUID.randomUUID() + "-" + safeName);
            Files.write(path, bytes);
            return documents.save(new SupportingDocument(contractId, safeName, path.toString()));
        } catch (IOException exception) {
            throw new IllegalStateException("failed to store attachment", exception);
        }
    }
}

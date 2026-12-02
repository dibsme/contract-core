package kr.go.easy.contract.service;

import kr.go.easy.contract.domain.contract.Contract;
import kr.go.easy.contract.domain.contract.ContractRepository;
import kr.go.easy.contract.domain.delivery.Artifact;
import kr.go.easy.contract.domain.delivery.ArtifactRepository;
import kr.go.easy.contract.domain.delivery.Delivery;
import kr.go.easy.contract.domain.delivery.DeliveryAttempt;
import kr.go.easy.contract.domain.delivery.DeliveryAttemptRepository;
import kr.go.easy.contract.domain.delivery.DeliveryRepository;
import kr.go.easy.contract.global.web.NotFoundException;
import kr.go.easy.contract.modusign.ModusignClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class DeliveryService {

    private final ContractRepository contracts;
    private final ArtifactRepository artifacts;
    private final DeliveryRepository deliveries;
    private final DeliveryAttemptRepository attempts;
    private final ModusignClient modusignClient;
    private final Path storageDir;

    public DeliveryService(ContractRepository contracts, ArtifactRepository artifacts,
                           DeliveryRepository deliveries, DeliveryAttemptRepository attempts,
                           ModusignClient modusignClient,
                           @Value("${contract.storage.dir:${java.io.tmpdir}/contract-core-storage}") String storageDir) {
        this.contracts = contracts;
        this.artifacts = artifacts;
        this.deliveries = deliveries;
        this.attempts = attempts;
        this.modusignClient = modusignClient;
        this.storageDir = Path.of(storageDir);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public UUID archiveCompleted(UUID contractId) {
        Delivery existing = deliveries.findByContractId(contractId).orElse(null);
        if (existing != null) {
            return existing.getDeliveryId();
        }
        Contract contract = contracts.findById(contractId)
                .orElseThrow(() -> new NotFoundException("contract not found"));
        byte[] pdf = modusignClient.download(contract.getModusignDocumentId(), "PDF");
        byte[] audit = modusignClient.download(contract.getModusignDocumentId(), "AUDIT");
        saveArtifact(contractId, "FINAL_PDF", "final.pdf", pdf);
        saveArtifact(contractId, "AUDIT_TRAIL", "audit.pdf", audit);
        Delivery delivery = deliveries.save(new Delivery(contractId));
        return delivery.getDeliveryId();
    }

    @Transactional
    public byte[] file(String tenantId, UUID deliveryId) {
        Delivery delivery = loadForTenant(tenantId, deliveryId);
        byte[] content = readFinalPdf(delivery.getContractId());
        attempts.save(new DeliveryAttempt(delivery.getDeliveryId(), "API_DOWNLOAD", "DOWNLOADED", null));
        return content;
    }

    @Transactional
    public byte[] fileForWorkerPortal(UUID contractId) {
        Delivery delivery = deliveries.findByContractId(contractId)
                .orElseThrow(() -> new NotFoundException("delivery not found"));
        byte[] content = readFinalPdf(contractId);
        attempts.save(new DeliveryAttempt(delivery.getDeliveryId(), "PORTAL_DOWNLOAD", "DOWNLOADED", null));
        return content;
    }

    @Transactional
    public Delivery confirmReceipt(String tenantId, UUID deliveryId) {
        Delivery delivery = loadForTenant(tenantId, deliveryId);
        return markReceived(delivery, "API_RECEIPT");
    }

    @Transactional
    public Delivery confirmReceiptForWorkerPortal(UUID contractId) {
        Delivery delivery = deliveries.findByContractId(contractId)
                .orElseThrow(() -> new NotFoundException("delivery not found"));
        return markReceived(delivery, "PORTAL_RECEIPT");
    }

    private Delivery markReceived(Delivery delivery, String channel) {
        delivery.confirmReceipt(Instant.now());
        deliveries.save(delivery);
        attempts.save(new DeliveryAttempt(delivery.getDeliveryId(), channel, "RECEIPT_CONFIRMED", null));
        return delivery;
    }

    private byte[] readFinalPdf(UUID contractId) {
        Artifact artifact = artifacts.findByContractIdAndKind(contractId, "FINAL_PDF")
                .orElseThrow(() -> new NotFoundException("final pdf not found"));
        try {
            return Files.readAllBytes(Path.of(artifact.getStoredPath()));
        } catch (IOException exception) {
            throw new IllegalStateException("failed to read archived pdf", exception);
        }
    }

    private void saveArtifact(UUID contractId, String kind, String filename, byte[] bytes) {
        Path contractDir = storageDir.resolve(contractId.toString());
        try {
            Files.createDirectories(contractDir);
            Path filePath = contractDir.resolve(filename);
            Files.write(filePath, bytes);
            artifacts.save(new Artifact(contractId, kind, sha256(bytes), filePath.toString()));
        } catch (IOException exception) {
            throw new IllegalStateException("failed to write artifact " + kind, exception);
        }
    }

    private Delivery loadForTenant(String tenantId, UUID deliveryId) {
        Delivery delivery = deliveries.findById(deliveryId)
                .orElseThrow(() -> new NotFoundException("delivery not found"));
        contracts.findByIdAndTenantId(delivery.getContractId(), tenantId)
                .orElseThrow(() -> new NotFoundException("delivery not found"));
        return delivery;
    }

    private static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }
}

package kr.go.easy.contract.service;

import kr.go.easy.contract.domain.contract.ContractHistory;
import kr.go.easy.contract.domain.contract.ContractHistoryRepository;
import kr.go.easy.contract.domain.contract.ContractRepository;
import kr.go.easy.contract.domain.contract.ContractStatus;
import kr.go.easy.contract.domain.delivery.ArtifactRepository;
import kr.go.easy.contract.domain.delivery.Delivery;
import kr.go.easy.contract.domain.delivery.DeliveryAttemptRepository;
import kr.go.easy.contract.domain.delivery.DeliveryRepository;
import kr.go.easy.contract.domain.tenant.NotificationType;
import kr.go.easy.contract.domain.tenant.Tenant;
import kr.go.easy.contract.domain.tenant.TenantRepository;
import kr.go.easy.contract.modusign.InMemoryModusignClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class DeliveryServiceTest {

    @Autowired ContractEngine engine;
    @Autowired TenantRepository tenants;
    @Autowired ContractRepository contracts;
    @Autowired ContractHistoryRepository histories;
    @Autowired ArtifactRepository artifacts;
    @Autowired DeliveryRepository deliveries;
    @Autowired DeliveryAttemptRepository attempts;
    @Autowired InMemoryModusignClient modusign;
    @Autowired MockMvc mvc;

    @BeforeEach
    void setUp() {
        if (!tenants.existsById("DEL")) {
            tenants.save(new Tenant("DEL", "교부기관", NotificationType.PORTAL_DELEGATED, "del-api-key"));
        }
    }

    @Test
    void archivesFinalPdfAndAuditTrailAndConfirmsReceiptIdempotently() throws Exception {
        ContractView sent = dispatchSample();
        modusign.completeWorker(sent.modusignDocumentId(), "강릉시", "1층");
        engine.onProviderEvent(sent.modusignDocumentId());

        var storedArtifacts = artifacts.findByContractId(sent.contractId());
        assertThat(storedArtifacts).hasSize(2);
        assertThat(Files.exists(Path.of(storedArtifacts.get(0).getStoredPath()))).isTrue();

        Delivery delivery = deliveries.findByContractId(sent.contractId()).orElseThrow();
        assertThat(delivery.getStatus()).isEqualTo("PENDING");

        byte[] pdf = mvc.perform(get("/api/v1/deliveries/" + delivery.getDeliveryId() + "/file")
                        .header("X-Api-Key", "del-api-key"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdf)).contains("final-pdf");

        mvc.perform(post("/api/v1/deliveries/" + delivery.getDeliveryId() + "/receipt")
                        .header("X-Api-Key", "del-api-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECEIVED"));
        Instant firstReceived = deliveries.findById(delivery.getDeliveryId()).orElseThrow().getReceivedAt();

        mvc.perform(post("/api/v1/deliveries/" + delivery.getDeliveryId() + "/receipt")
                        .header("X-Api-Key", "del-api-key"))
                .andExpect(status().isOk());
        assertThat(deliveries.findById(delivery.getDeliveryId()).orElseThrow().getReceivedAt()).isEqualTo(firstReceived);
        assertThat(attempts.findByDeliveryIdOrderByCreatedAtAsc(delivery.getDeliveryId())).hasSize(3);
    }

    @Test
    void keepsCompletedStatusWhenArchiveFails() {
        ContractView sent = dispatchSample();
        modusign.completeWorker(sent.modusignDocumentId(), "속초시", "2층");
        modusign.failNextDownload();
        engine.onProviderEvent(sent.modusignDocumentId());

        assertThat(contracts.findById(sent.contractId()).orElseThrow().getStatus()).isEqualTo(ContractStatus.COMPLETED);
        assertThat(deliveries.findByContractId(sent.contractId())).isEmpty();
        assertThat(histories.findByContractIdOrderByHistoryIdAsc(sent.contractId()))
                .extracting(ContractHistory::getEventType)
                .contains("ARCHIVE_FAILED");
    }

    private ContractView dispatchSample() {
        ContractView created = engine.create("DEL", new CreateContractCommand(
                "99", "일반계약", "{}", null, "김고용", "01011112222", "이근로", "01033334444"));
        engine.signEmployer("DEL", created.contractId(), "data:image/png;base64,SIG");
        return engine.dispatch("DEL", created.contractId(), "idem-" + UUID.randomUUID());
    }
}

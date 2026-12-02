package kr.go.easy.contract.service;

import kr.go.easy.contract.domain.contract.Contract;
import kr.go.easy.contract.domain.contract.ContractHistoryRepository;
import kr.go.easy.contract.domain.contract.ContractRepository;
import kr.go.easy.contract.domain.contract.ContractStatus;
import kr.go.easy.contract.domain.contract.ParticipantRole;
import kr.go.easy.contract.domain.contract.SigningStatus;
import kr.go.easy.contract.domain.tenant.NotificationType;
import kr.go.easy.contract.domain.tenant.Tenant;
import kr.go.easy.contract.domain.tenant.TenantRepository;
import kr.go.easy.contract.domain.webhook.OutboxEvent;
import kr.go.easy.contract.domain.webhook.OutboxRepository;
import kr.go.easy.contract.global.crypto.AesEncryptor;
import kr.go.easy.contract.global.web.ConflictException;
import kr.go.easy.contract.modusign.InMemoryModusignClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class ContractEngineTest {

    @Autowired ContractEngine engine;
    @Autowired TenantRepository tenants;
    @Autowired ContractRepository contracts;
    @Autowired ContractHistoryRepository histories;
    @Autowired OutboxRepository outbox;
    @Autowired InMemoryModusignClient modusign;
    @Autowired AesEncryptor aes;

    @BeforeEach
    void setUp() {
        if (!tenants.existsById("GWD")) {
            Tenant tenant = new Tenant("GWD", "강원", NotificationType.PORTAL_DELEGATED, "gwd-key");
            tenant.configureWebhook("http://localhost:8080/webhook", "secret");
            tenants.save(tenant);
        }
    }

    @Test
    void enforcesEmployerFirstLifecycleAndCompletesOnWorkerSign() {
        ContractView created = engine.create("GWD", cmd("05", "{\"hourlyWage\":\"10500\"}"));
        assertThat(created.status()).isEqualTo(ContractStatus.DRAFT);

        assertThatThrownBy(() -> engine.dispatch("GWD", created.contractId(), "idem-1"))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> engine.workerSigningLink("GWD", created.contractId()))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> engine.signEmployer("GWD", created.contractId(), " "))
                .isInstanceOf(IllegalArgumentException.class);

        engine.signEmployer("GWD", created.contractId(), "data:image/png;base64,SIG");
        String key = "idem-" + created.contractId();
        int beforeCalls = modusign.createCalls();
        ContractView sent1 = engine.dispatch("GWD", created.contractId(), key);
        ContractView sent2 = engine.dispatch("GWD", created.contractId(), key);

        assertThat(sent1.status()).isEqualTo(ContractStatus.WAITING_WORKER);
        assertThat(sent2.status()).isEqualTo(ContractStatus.WAITING_WORKER);
        assertThat(modusign.createCalls()).isEqualTo(beforeCalls + 1);
        assertThat(engine.workerSigningLink("GWD", created.contractId())).contains(sent1.modusignDocumentId());

        modusign.completeWorker(sent1.modusignDocumentId(), "강원특별자치도 춘천시", "101호");
        engine.onProviderEvent(sent1.modusignDocumentId());

        Contract completed = contracts.findById(created.contractId()).orElseThrow();
        assertThat(completed.getStatus()).isEqualTo(ContractStatus.COMPLETED);
        var worker = completed.participant(ParticipantRole.WORKER);
        assertThat(worker.getExtractedAddress()).isNotEqualTo("강원특별자치도 춘천시");
        assertThat(aes.decrypt(worker.getExtractedAddress())).isEqualTo("강원특별자치도 춘천시");
        assertThat(aes.decrypt(worker.getExtractedAddressDetail())).isEqualTo("101호");
        assertThat(outbox.findByContractIdOrderByCreatedAtAsc(created.contractId()))
                .extracting(OutboxEvent::getEventType)
                .containsExactly("CONTRACT_CREATED", "CONTRACT_COMPLETED", "WORKER_ADDRESS_SYNCED");
        assertThatThrownBy(() -> engine.cancel("GWD", created.contractId()))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void rejectsWithAbortMessageAndDuplicatesWithoutSignaturesOrAddress() {
        ContractView created = engine.create("GWD", cmd("99", "{\"wage\":\"2500000\"}"));
        engine.signEmployer("GWD", created.contractId(), "data:image/png;base64,SIG");
        ContractView sent = engine.dispatch("GWD", created.contractId(), "idem-" + UUID.randomUUID());

        modusign.reject(sent.modusignDocumentId(), "시급이 다름");
        engine.onProviderEvent(sent.modusignDocumentId());

        Contract rejected = contracts.findById(created.contractId()).orElseThrow();
        assertThat(rejected.getStatus()).isEqualTo(ContractStatus.REJECTED);
        assertThat(rejected.getRejectReason()).isEqualTo("시급이 다름");
        assertThat(outbox.findByContractIdOrderByCreatedAtAsc(created.contractId()))
                .extracting(OutboxEvent::getEventType)
                .containsExactly("CONTRACT_CREATED", "CONTRACT_REJECTED");

        ContractView duplicated = engine.duplicate("GWD", created.contractId());
        Contract copy = contracts.findById(duplicated.contractId()).orElseThrow();
        assertThat(copy.getContractId()).isNotEqualTo(created.contractId());
        assertThat(copy.getStatus()).isEqualTo(ContractStatus.DRAFT);
        assertThat(copy.getSourceContractId()).isEqualTo(created.contractId());
        assertThat(copy.getContractDataJson()).isEqualTo("{\"wage\":\"2500000\"}");
        assertThat(copy.participant(ParticipantRole.EMPLOYER).getSigningStatus()).isEqualTo(SigningStatus.WAITING);
        assertThat(copy.participant(ParticipantRole.EMPLOYER).getSignatureData()).isNull();
        assertThat(copy.participant(ParticipantRole.WORKER).getExtractedAddress()).isNull();
    }

    @Test
    void rejectsVersionMismatchOrNonDraftUpdate() {
        ContractView created = engine.create("GWD", cmd("99", "{}"));
        assertThatThrownBy(() -> engine.update("GWD", created.contractId(), 999L, cmd("99", "{\"a\":1}")))
                .isInstanceOf(ConflictException.class);
        engine.signEmployer("GWD", created.contractId(), "data:image/png;base64,SIG");
        engine.dispatch("GWD", created.contractId(), "idem-" + UUID.randomUUID());
        assertThatThrownBy(() -> engine.update("GWD", created.contractId(), created.version(), cmd("99", "{}")))
                .isInstanceOf(ConflictException.class);
    }

    private CreateContractCommand cmd(String type, String json) {
        return new CreateContractCommand(type, "근로계약서", json, "1001", "김고용", "01011112222", "이근로", "01033334444");
    }
}

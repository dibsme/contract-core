package kr.go.easy.contract;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import kr.go.easy.contract.domain.tenant.NotificationType;
import kr.go.easy.contract.domain.tenant.Tenant;
import kr.go.easy.contract.domain.tenant.TenantRepository;
import kr.go.easy.contract.domain.webhook.OutboxEvent;
import kr.go.easy.contract.domain.webhook.OutboxRepository;
import kr.go.easy.contract.global.crypto.HmacSigner;
import kr.go.easy.contract.modusign.InMemoryModusignClient;
import kr.go.easy.contract.webhook.OutboxDispatcher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.client.RestTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "contract.outbox.scheduler.enabled=false")
@AutoConfigureMockMvc
class EndToEndLifecycleTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired TenantRepository tenants;
    @Autowired OutboxRepository outbox;
    @Autowired InMemoryModusignClient modusign;

    @BeforeEach
    void setUp() {
        outbox.deleteAll();
        if (!tenants.existsById("E2E_GWD")) {
            Tenant t = new Tenant("E2E_GWD", "강원혜택이지", NotificationType.PORTAL_DELEGATED, "e2e-key");
            t.configureWebhook("http://gwd.local/api/benefits/labor/core-webhook", "e2e-wh-secret");
            tenants.save(t);
        }
    }

    @Test
    void runsPathACompletionAndPathBRejectionWithDuplicate() throws Exception {
        // Path A: employer creates & pre-signs -> dispatch -> worker signs with address -> COMPLETED + PDF + Outbox
        String contractId = createSignAndDispatch("9001");
        String docId = "doc-idem-" + contractId;

        mvc.perform(post("/api/v1/contracts/" + contractId + "/signing-link")
                        .header("X-Api-Key", "e2e-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").isNotEmpty());

        modusign.completeWorker(docId, "강원특별자치도 춘천시 중앙로 1", "본관 2층");
        mvc.perform(post("/webhook/modusign")
                        .header("X-Modusign-Token", "test-modusign-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documentId\":\"" + docId + "\",\"eventId\":\"evt-a-" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isOk());

        MvcResult preview = mvc.perform(get("/api/v1/contracts/" + contractId + "/preview")
                        .header("X-Api-Key", "e2e-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andReturn();
        String deliveryId = json.readTree(preview.getResponse().getContentAsString()).path("deliveryId").asText();

        mvc.perform(get("/api/v1/deliveries/" + deliveryId + "/file").header("X-Api-Key", "e2e-key"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/deliveries/" + deliveryId + "/receipt").header("X-Api-Key", "e2e-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECEIVED"));

        var eventsA = outbox.findByContractIdOrderByCreatedAtAsc(UUID.fromString(contractId));
        assertThat(eventsA).extracting(OutboxEvent::getEventType)
                .containsExactly("CONTRACT_CREATED", "CONTRACT_COMPLETED", "WORKER_ADDRESS_SYNCED");

        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.createServer(restTemplate);
        for (OutboxEvent ev : eventsA) {
            server.expect(requestTo("http://gwd.local/api/benefits/labor/core-webhook"))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(header("X-Core-Signature", HmacSigner.sign("e2e-wh-secret", ev.getPayload())))
                    .andRespond(withStatus(HttpStatus.OK));
        }

        // Path B: worker rejects -> abort.message extracted -> employer duplicates and re-dispatches
        String rejectedId = createSignAndDispatch("9002");
        String rejectedDocId = "doc-idem-" + rejectedId;
        modusign.reject(rejectedDocId, "시급 조건 상이");
        mvc.perform(post("/webhook/modusign")
                        .header("X-Modusign-Token", "test-modusign-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documentId\":\"" + rejectedDocId + "\",\"eventId\":\"evt-b-" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/contracts/" + rejectedId).header("X-Api-Key", "e2e-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectReason").value("시급 조건 상이"));

        var eventsB = outbox.findByContractIdOrderByCreatedAtAsc(UUID.fromString(rejectedId));
        for (OutboxEvent ev : eventsB) {
            server.expect(requestTo("http://gwd.local/api/benefits/labor/core-webhook"))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(header("X-Core-Signature", HmacSigner.sign("e2e-wh-secret", ev.getPayload())))
                    .andRespond(withStatus(HttpStatus.OK));
        }

        new OutboxDispatcher(outbox, tenants, restTemplate).dispatchDue();
        server.verify();

        MvcResult duplicated = mvc.perform(post("/api/v1/contracts/" + rejectedId + "/duplicate")
                        .header("X-Api-Key", "e2e-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn();
        JsonNode dupNode = json.readTree(duplicated.getResponse().getContentAsString());
        assertThat(dupNode.path("contractId").asText()).isNotEqualTo(rejectedId);
    }

    private String createSignAndDispatch(String extRef) throws Exception {
        MvcResult created = mvc.perform(post("/api/v1/contracts")
                        .header("X-Api-Key", "e2e-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "contractType":"05",
                                  "title":"단시간 근로계약",
                                  "contractDataJson":"{\\"hourlyWage\\":\\"11000\\"}",
                                  "externalReferenceId":"%s",
                                  "employerName":"김고용",
                                  "employerPhone":"01011112222",
                                  "workerName":"이근로",
                                  "workerPhone":"01033334444"
                                }
                                """.formatted(extRef)))
                .andExpect(status().isOk())
                .andReturn();
        String id = json.readTree(created.getResponse().getContentAsString()).path("contractId").asText();
        mvc.perform(post("/api/v1/contracts/" + id + "/employer-sign")
                        .header("X-Api-Key", "e2e-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"signatureData\":\"data:image/png;base64,SIG\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/contracts/" + id + "/dispatch")
                        .header("X-Api-Key", "e2e-key")
                        .header("Idempotency-Key", "idem-" + id))
                .andExpect(status().isOk());
        return id;
    }
}

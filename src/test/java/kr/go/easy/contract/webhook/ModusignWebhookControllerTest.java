package kr.go.easy.contract.webhook;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.go.easy.contract.domain.contract.ContractHistory;
import kr.go.easy.contract.domain.contract.ContractHistoryRepository;
import kr.go.easy.contract.domain.tenant.NotificationType;
import kr.go.easy.contract.domain.tenant.Tenant;
import kr.go.easy.contract.domain.tenant.TenantRepository;
import kr.go.easy.contract.modusign.InMemoryModusignClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ModusignWebhookControllerTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired TenantRepository tenants;
    @Autowired ContractHistoryRepository histories;
    @Autowired InMemoryModusignClient modusign;

    @BeforeEach
    void setUp() {
        if (!tenants.existsById("WH_GWD")) {
            tenants.save(new Tenant("WH_GWD", "강원웹훅", NotificationType.PORTAL_DELEGATED, "wh-gwd-key"));
        }
    }

    @Test
    void processesCompletionIdempotentlyAndExtractsWorkerAddress() throws Exception {
        String id = createAndDispatch();
        String docId = "doc-idem-" + id;
        modusign.completeWorker(docId, "강원특별자치도 원주시", "202호");

        mvc.perform(post("/webhook/modusign")
                        .header("X-Modusign-Token", "wrong")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documentId\":\"" + docId + "\",\"eventId\":\"evt-1\"}"))
                .andExpect(status().isUnauthorized());

        String eventId = "evt-" + UUID.randomUUID();
        String payload = "{\"documentId\":\"" + docId + "\",\"eventId\":\"" + eventId + "\"}";
        mvc.perform(post("/webhook/modusign")
                        .header("X-Modusign-Token", "test-modusign-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk());
        mvc.perform(post("/webhook/modusign")
                        .header("X-Modusign-Token", "test-modusign-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/contracts/" + id).header("X-Api-Key", "wh-gwd-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
        mvc.perform(get("/api/v1/contracts/" + id + "/worker-address").header("X-Api-Key", "wh-gwd-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workerAddress").value("강원특별자치도 원주시"))
                .andExpect(jsonPath("$.workerAddressDetail").value("202호"));

        long completedCount = histories.findByContractIdOrderByHistoryIdAsc(UUID.fromString(id)).stream()
                .map(ContractHistory::getEventType)
                .filter("COMPLETED"::equals)
                .count();
        assertThat(completedCount).isEqualTo(1);
    }

    @Test
    void processesRejectionAndExposesRejectReason() throws Exception {
        String id = createAndDispatch();
        String docId = "doc-idem-" + id;
        modusign.reject(docId, "시급이 다름");

        mvc.perform(post("/webhook/modusign")
                        .header("X-Modusign-Token", "test-modusign-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documentId\":\"" + docId + "\",\"eventId\":\"evt-" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/contracts/" + id).header("X-Api-Key", "wh-gwd-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectReason").value("시급이 다름"));
    }

    private String createAndDispatch() throws Exception {
        MvcResult created = mvc.perform(post("/api/v1/contracts")
                        .header("X-Api-Key", "wh-gwd-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "contractType":"99",
                                  "title":"일반 근로계약",
                                  "contractDataJson":"{}",
                                  "employerName":"김고용",
                                  "employerPhone":"01011112222",
                                  "workerName":"이근로",
                                  "workerPhone":"01033334444"
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String id = json.readTree(created.getResponse().getContentAsString()).path("contractId").asText();
        mvc.perform(post("/api/v1/contracts/" + id + "/employer-sign")
                        .header("X-Api-Key", "wh-gwd-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"signatureData\":\"data:image/png;base64,SIG\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/contracts/" + id + "/dispatch")
                        .header("X-Api-Key", "wh-gwd-key")
                        .header("Idempotency-Key", "idem-" + id))
                .andExpect(status().isOk());
        return id;
    }
}

package kr.go.easy.contract.api.v1;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import kr.go.easy.contract.domain.tenant.NotificationType;
import kr.go.easy.contract.domain.tenant.Tenant;
import kr.go.easy.contract.domain.tenant.TenantRepository;
import kr.go.easy.contract.modusign.InMemoryModusignClient;
import kr.go.easy.contract.service.ContractEngine;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ContractControllerTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired TenantRepository tenants;
    @Autowired InMemoryModusignClient modusign;
    @Autowired ContractEngine engine;

    @BeforeEach
    void setUp() {
        if (!tenants.existsById("GWD")) {
            tenants.save(new Tenant("GWD", "강원", NotificationType.PORTAL_DELEGATED, "api-gwd"));
        }
        if (!tenants.existsById("OTHER")) {
            tenants.save(new Tenant("OTHER", "타기관", NotificationType.PORTAL_DELEGATED, "api-other"));
        }
    }

    @Test
    void enforcesApiKeyLifecycleAndTenantIsolation() throws Exception {
        String body = """
                {
                  "contractType":"05",
                  "title":"단시간 근로계약",
                  "contractDataJson":"{\\"hourlyWage\\":\\"10500\\"}",
                  "externalReferenceId":"555",
                  "employerName":"김고용",
                  "employerPhone":"01011112222",
                  "workerName":"이근로",
                  "workerPhone":"01033334444"
                }
                """;
        mvc.perform(post("/api/v1/contracts").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());

        MvcResult created = mvc.perform(post("/api/v1/contracts")
                        .header("X-Api-Key", "api-gwd")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn();
        String id = json.readTree(created.getResponse().getContentAsString()).path("contractId").asText();

        mvc.perform(post("/api/v1/contracts/" + id + "/dispatch")
                        .header("X-Api-Key", "api-gwd")
                        .header("Idempotency-Key", "k-1"))
                .andExpect(status().isConflict());

        mvc.perform(post("/api/v1/contracts/" + id + "/employer-sign")
                        .header("X-Api-Key", "api-gwd")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"signatureData\":\"data:image/png;base64,SIG\"}"))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/contracts/" + id + "/dispatch")
                        .header("X-Api-Key", "api-gwd"))
                .andExpect(status().isBadRequest());

        MvcResult dispatched = mvc.perform(post("/api/v1/contracts/" + id + "/dispatch")
                        .header("X-Api-Key", "api-gwd")
                        .header("Idempotency-Key", "idem-" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITING_WORKER"))
                .andReturn();
        String docId = json.readTree(dispatched.getResponse().getContentAsString()).path("modusignDocumentId").asText();

        mvc.perform(post("/api/v1/contracts/" + id + "/signing-link")
                        .header("X-Api-Key", "api-gwd"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.url").isNotEmpty());

        mvc.perform(get("/api/v1/contracts/" + id)
                        .header("X-Api-Key", "api-other"))
                .andExpect(status().isNotFound());

        modusign.reject(docId, "근무시간 불일치");
        engine.onProviderEvent(docId);

        mvc.perform(get("/api/v1/contracts/" + id).header("X-Api-Key", "api-gwd"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectReason").value("근무시간 불일치"));

        MvcResult dup = mvc.perform(post("/api/v1/contracts/" + id + "/duplicate")
                        .header("X-Api-Key", "api-gwd"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn();
        JsonNode dupJson = json.readTree(dup.getResponse().getContentAsString());
        assertThat(UUID.fromString(dupJson.path("contractId").asText())).isNotEqualTo(UUID.fromString(id));
    }
}

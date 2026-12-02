package kr.go.easy.contract.portal;

import kr.go.easy.contract.domain.template.TemplateVersion;
import kr.go.easy.contract.domain.template.TemplateVersionRepository;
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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PortalEmployerFlowTest {

    @Autowired MockMvc mvc;
    @Autowired TenantRepository tenants;
    @Autowired TemplateVersionRepository templates;
    @Autowired InMemoryModusignClient modusign;
    @Autowired ContractEngine engine;

    @BeforeEach
    void setUp() {
        if (tenants.findByApiKey("stand-portal-key").isEmpty()) {
            tenants.save(new Tenant("STAND_P", "단독", NotificationType.CORE_DIRECT, "stand-portal-key"));
            templates.save(new TemplateVersion("STAND_P", "99", 1, "tenant-template-99"));
        }
        if (tenants.findByApiKey("frame-portal-key").isEmpty()) {
            Tenant framed = new Tenant("FRAME_P", "아이프레임", NotificationType.CORE_DIRECT, "frame-portal-key");
            framed.allowIframe(true);
            tenants.save(framed);
        }
    }

    @Test
    void employerCreatesSignsDispatchesAndDuplicatesOnReject() throws Exception {
        MockHttpSession session = login("stand-portal-key");
        mvc.perform(get("/portal/contracts/new").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-step=\"1\"")))
                .andExpect(content().string(containsString("data-step=\"4\"")))
                .andExpect(content().string(containsString("preparePayload()")));
        MvcResult created = mvc.perform(post("/portal/contracts").session(session)
                        .param("contractType", "99").param("title", "카페 근로계약")
                        .param("employerName", "김고용").param("employerPhone", "01011112222")
                        .param("workerName", "이근로").param("workerPhone", "01033334444"))
                .andExpect(status().is3xxRedirection()).andReturn();
        String detail = created.getResponse().getRedirectedUrl();

        mvc.perform(post(detail + "/employer-sign").session(session)
                        .param("signatureData", "data:image/png;base64,SIG"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post(detail + "/dispatch").session(session))
                .andExpect(status().is3xxRedirection());
        assertThat(modusign.lastTemplateId()).isEqualTo("tenant-template-99");

        mvc.perform(get(detail).session(session))
                .andExpect(content().string(containsString("target=\"_blank\"")))
                .andExpect(content().string(not(containsString("<iframe"))));

        String contractId = detail.substring(detail.lastIndexOf('/') + 1);
        String docId = engine.preview("STAND_P", java.util.UUID.fromString(contractId)) != null
                ? modusign.lastCreateCommand().idempotencyKey() : "";
        modusign.reject("doc-" + docId, "휴게시간 누락");
        engine.onProviderEvent("doc-" + docId);

        mvc.perform(get(detail).session(session))
                .andExpect(content().string(containsString("휴게시간 누락")))
                .andExpect(content().string(containsString("복제하여 재작성")));

        MvcResult dup = mvc.perform(post(detail + "/duplicate").session(session))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        assertThat(dup.getResponse().getRedirectedUrl()).isNotEqualTo(detail);
    }

    @Test
    void youthContractRequiresAttachmentAndIframeIsOptIn() throws Exception {
        MockHttpSession session = login("stand-portal-key");
        MvcResult created = mvc.perform(post("/portal/contracts").session(session)
                        .param("contractType", "03").param("title", "연소 근로계약")
                        .param("employerName", "김고용").param("employerPhone", "01011112222")
                        .param("workerName", "이연소").param("workerPhone", "01055556666"))
                .andExpect(status().is3xxRedirection()).andReturn();
        String detail = created.getResponse().getRedirectedUrl();

        mvc.perform(post(detail + "/employer-sign").session(session)
                        .param("signatureData", "data:image/png;base64,SIG"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post(detail + "/dispatch").session(session)).andExpect(status().isConflict());
        mvc.perform(multipart(detail + "/attachments")
                        .file(new MockMultipartFile("file", "consent.pdf", "application/pdf", new byte[]{1}))
                        .session(session))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post(detail + "/dispatch").session(session)).andExpect(status().is3xxRedirection());

        MockHttpSession framed = login("frame-portal-key");
        MvcResult framedDraft = mvc.perform(post("/portal/contracts").session(framed)
                        .param("contractType", "99").param("title", "내장 서명")
                        .param("employerName", "박고용").param("employerPhone", "01077778888")
                        .param("workerName", "최근로").param("workerPhone", "01099990000"))
                .andExpect(status().is3xxRedirection()).andReturn();
        String framedDetail = framedDraft.getResponse().getRedirectedUrl();
        mvc.perform(post(framedDetail + "/employer-sign").session(framed)
                        .param("signatureData", "data:image/png;base64,SIG"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post(framedDetail + "/dispatch").session(framed)).andExpect(status().is3xxRedirection());
        mvc.perform(get(framedDetail).session(framed))
                .andExpect(content().string(containsString("<iframe")));
    }

    private MockHttpSession login(String apiKey) throws Exception {
        MvcResult login = mvc.perform(post("/portal/login").param("apiKey", apiKey))
                .andExpect(status().is3xxRedirection()).andReturn();
        return (MockHttpSession) login.getRequest().getSession();
    }
}

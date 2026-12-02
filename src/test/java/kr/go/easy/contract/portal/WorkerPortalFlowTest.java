package kr.go.easy.contract.portal;

import kr.go.easy.contract.domain.delivery.DeliveryRepository;
import kr.go.easy.contract.domain.tenant.NotificationType;
import kr.go.easy.contract.domain.tenant.Tenant;
import kr.go.easy.contract.domain.tenant.TenantRepository;
import kr.go.easy.contract.modusign.InMemoryModusignClient;
import kr.go.easy.contract.service.ContractEngine;
import kr.go.easy.contract.service.ContractView;
import kr.go.easy.contract.service.CreateContractCommand;
import kr.go.easy.contract.service.NotificationSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class WorkerPortalFlowTest {

    @Autowired MockMvc mvc;
    @Autowired TenantRepository tenants;
    @Autowired ContractEngine engine;
    @Autowired InMemoryModusignClient modusign;
    @Autowired DeliveryRepository deliveries;
    @MockBean NotificationSender notifications;

    @BeforeEach
    void setUp() {
        if (!tenants.existsById("W_DIR")) {
            tenants.save(new Tenant("W_DIR", "근로자포털", NotificationType.CORE_DIRECT, "w-dir-key"));
        }
    }

    @Test
    void workerVerifiesOtpToSignAndDownloadsAndConfirmsDelivery() throws Exception {
        ContractView created = engine.create("W_DIR", new CreateContractCommand(
                "99", "독립 표준계약", "{}", null, "김고용", "01011112222", "이근로", "01022223333"));
        engine.signEmployer("W_DIR", created.contractId(), "data:image/png;base64,SIG");
        ContractView sent = engine.dispatch("W_DIR", created.contractId(), "idem-" + UUID.randomUUID());

        ArgumentCaptor<String> msg = ArgumentCaptor.forClass(String.class);
        verify(notifications, atLeastOnce()).send(eq("01022223333"), msg.capture());
        String invitePath = msg.getValue().substring(msg.getValue().indexOf("/portal/invite/"));

        MockHttpSession workerSession = new MockHttpSession();
        mvc.perform(get(invitePath).session(workerSession))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("id=\"signing-link\""))));

        mvc.perform(post(invitePath + "/otp").session(workerSession))
                .andExpect(status().is3xxRedirection());
        verify(notifications, atLeastOnce()).send(eq("01022223333"), msg.capture());
        String otpMsg = msg.getValue();
        String otp = otpMsg.substring(otpMsg.lastIndexOf('[') + 1, otpMsg.lastIndexOf(']'));

        mvc.perform(post(invitePath + "/verify").session(workerSession).param("otp", otp))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get(invitePath).session(workerSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"signing-link\"")));

        modusign.completeWorker(sent.modusignDocumentId(), "강원특별자치도 삼척시", "301호");
        engine.onProviderEvent(sent.modusignDocumentId());

        verify(notifications, atLeastOnce()).send(eq("01022223333"), msg.capture());
        String deliveryPath = msg.getValue().substring(msg.getValue().indexOf("/portal/delivery/"));

        MockHttpSession deliverySession = new MockHttpSession();
        mvc.perform(post(deliveryPath + "/otp").session(deliverySession))
                .andExpect(status().is3xxRedirection());
        verify(notifications, atLeastOnce()).send(eq("01022223333"), msg.capture());
        String dOtpMsg = msg.getValue();
        String dOtp = dOtpMsg.substring(dOtpMsg.lastIndexOf('[') + 1, dOtpMsg.lastIndexOf(']'));

        mvc.perform(post(deliveryPath + "/verify").session(deliverySession).param("otp", dOtp))
                .andExpect(status().is3xxRedirection());

        byte[] pdf = mvc.perform(get(deliveryPath + "/file").session(deliverySession))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdf)).contains("final-pdf");

        mvc.perform(post(deliveryPath + "/receipt").session(deliverySession))
                .andExpect(status().is3xxRedirection());
        assertThat(deliveries.findByContractId(created.contractId()).orElseThrow().getStatus()).isEqualTo("RECEIVED");
    }
}

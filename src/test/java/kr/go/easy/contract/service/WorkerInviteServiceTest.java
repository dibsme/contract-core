package kr.go.easy.contract.service;

import kr.go.easy.contract.domain.invite.ContractInvite;
import kr.go.easy.contract.domain.invite.ContractInviteRepository;
import kr.go.easy.contract.domain.tenant.NotificationType;
import kr.go.easy.contract.domain.tenant.Tenant;
import kr.go.easy.contract.domain.tenant.TenantRepository;
import kr.go.easy.contract.global.web.ConflictException;
import kr.go.easy.contract.global.web.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@SpringBootTest
class WorkerInviteServiceTest {

    @Autowired ContractEngine engine;
    @Autowired WorkerInviteService inviteService;
    @Autowired TenantRepository tenants;
    @Autowired ContractInviteRepository invites;
    @Autowired DispatchSupport dispatchSupport;
    @MockBean NotificationSender notifications;

    @BeforeEach
    void setUp() {
        if (!tenants.existsById("DIR")) {
            tenants.save(new Tenant("DIR", "독립기관", NotificationType.CORE_DIRECT, "dir-key"));
        }
        if (!tenants.existsById("PRT")) {
            tenants.save(new Tenant("PRT", "연계기관", NotificationType.PORTAL_DELEGATED, "prt-key"));
        }
    }

    @Test
    void storesOnlyHashedTokenAndVerifiesOtpForDirectTenant() {
        ContractView created = engine.create("DIR", new CreateContractCommand(
                "99", "독립계약", "{}", null, "김고용", "01011112222", "이근로", "01099998888"));
        engine.signEmployer("DIR", created.contractId(), "data:image/png;base64,SIG");
        engine.dispatch("DIR", created.contractId(), "idem-" + UUID.randomUUID());

        ArgumentCaptor<String> msg = ArgumentCaptor.forClass(String.class);
        verify(notifications, atLeastOnce()).send(eq("01099998888"), msg.capture());
        String token = msg.getValue().substring(msg.getValue().lastIndexOf("/") + 1);

        ContractInvite saved = inviteService.requireForPurpose(token, "SIGNING");
        assertThat(saved.getTokenHash()).isEqualTo(WorkerInviteService.sha256(token));
        assertThat(saved.getTokenHash()).isNotEqualTo(token);

        inviteService.issueOtp(token);
        verify(notifications, atLeastOnce()).send(eq("01099998888"), msg.capture());
        String otpMessage = msg.getValue();
        String otp = otpMessage.substring(otpMessage.indexOf('[') + 1, otpMessage.indexOf(']'));
        otp = otpMessage.substring(otpMessage.lastIndexOf('[') + 1, otpMessage.lastIndexOf(']'));

        String finalOtp = otp;
        assertThatThrownBy(() -> inviteService.verifyOtp(token, "000000"))
                .isInstanceOf(ConflictException.class);
        ContractInvite verified = inviteService.verifyOtp(token, finalOtp);
        assertThat(verified.getVerifiedAt()).isNotNull();
        assertThatThrownBy(() -> inviteService.require("invalid-token")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void doesNotNotifyForPortalDelegatedTenantAndEnforcesYouthAttachmentRule() {
        ContractView portalContract = engine.create("PRT", new CreateContractCommand(
                "99", "연계계약", "{}", "1", "김고용", "01011112222", "이근로", "01077776666"));
        engine.signEmployer("PRT", portalContract.contractId(), "data:image/png;base64,SIG");
        engine.dispatch("PRT", portalContract.contractId(), "idem-" + UUID.randomUUID());
        verify(notifications, never()).send(eq("01077776666"), org.mockito.ArgumentMatchers.anyString());

        ContractView youthNoAttach = engine.create("DIR", new CreateContractCommand(
                "03", "연소계약", "{}", null, "김고용", "01011112222", "이연소", "01055554444"));
        engine.signEmployer("DIR", youthNoAttach.contractId(), "data:image/png;base64,SIG");
        assertThatThrownBy(() -> engine.dispatch("DIR", youthNoAttach.contractId(), "idem-y1"))
                .isInstanceOf(ConflictException.class);

        dispatchSupport.store(youthNoAttach.contractId(), "consent.pdf", new byte[]{1, 2, 3});
        ContractView dispatched = engine.dispatch("DIR", youthNoAttach.contractId(), "idem-y2");
        assertThat(dispatched.status().name()).isEqualTo("WAITING_WORKER");
    }
}

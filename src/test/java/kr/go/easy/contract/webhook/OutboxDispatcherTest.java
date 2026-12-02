package kr.go.easy.contract.webhook;

import kr.go.easy.contract.domain.tenant.NotificationType;
import kr.go.easy.contract.domain.tenant.Tenant;
import kr.go.easy.contract.domain.tenant.TenantRepository;
import kr.go.easy.contract.domain.webhook.OutboxEvent;
import kr.go.easy.contract.domain.webhook.OutboxRepository;
import kr.go.easy.contract.global.crypto.HmacSigner;
import kr.go.easy.contract.service.OutboxWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

@SpringBootTest(properties = "contract.outbox.scheduler.enabled=false")
@ExtendWith(OutputCaptureExtension.class)
class OutboxDispatcherTest {

    @Autowired OutboxWriter writer;
    @Autowired OutboxRepository outbox;
    @Autowired TenantRepository tenants;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        outbox.deleteAll();
    }

    @Test
    void signsPayloadsRetriesFailuresSkipsDirectAndNeverLogsAddress(CapturedOutput output) {
        Tenant portal = new Tenant("OB_GWD", "강원", NotificationType.PORTAL_DELEGATED, "ob-gwd");
        portal.configureWebhook("http://portal.local/webhook", "wh-secret");
        tenants.save(portal);
        tenants.save(new Tenant("OB_DIRECT", "독립", NotificationType.CORE_DIRECT, "ob-direct"));

        UUID c1 = UUID.randomUUID();
        UUID c2 = UUID.randomUUID();
        writer.enqueue("OB_DIRECT", c2, "CONTRACT_CREATED", Map.of());
        assertThat(outbox.findByContractIdOrderByCreatedAtAsc(c2).get(0).getStatus()).isEqualTo("SKIPPED");

        writer.enqueue("OB_GWD", c1, "WORKER_ADDRESS_SYNCED", Map.of(
                "workerAddress", "비밀주소춘천시",
                "workerAddressDetail", "303호"
        ));
        OutboxEvent event = outbox.findByContractIdOrderByCreatedAtAsc(c1).get(0);
        String expectedSig = HmacSigner.sign("wh-secret", event.getPayload());

        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.createServer(restTemplate);
        OutboxDispatcher dispatcher = new OutboxDispatcher(outbox, tenants, restTemplate);

        server.expect(requestTo("http://portal.local/webhook"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Core-Event-Id", event.getEventId().toString()))
                .andExpect(header("X-Core-Signature", expectedSig))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("비밀주소춘천시")))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        dispatcher.dispatchDue();
        OutboxEvent failed = outbox.findById(event.getEventId()).orElseThrow();
        assertThat(failed.getStatus()).isEqualTo("PENDING");
        assertThat(failed.getAttemptCount()).isEqualTo(1);
        assertThat(output.getOut()).doesNotContain("비밀주소춘천시");

        failed = OutboxEvent.create(UUID.randomUUID(), "OB_GWD", c1, "CONTRACT_REJECTED",
                "{\"rejectReason\":\"시급 불일치\"}", "PENDING");
        outbox.save(failed);

        server.reset();
        server.expect(requestTo("http://portal.local/webhook"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("시급 불일치")))
                .andRespond(withStatus(HttpStatus.OK).contentType(MediaType.APPLICATION_JSON));
        dispatcher.dispatchDue();

        assertThat(outbox.findById(failed.getEventId()).orElseThrow().getStatus()).isEqualTo("SENT");
        assertThat(output.getOut()).doesNotContain("비밀주소춘천시");
    }
}

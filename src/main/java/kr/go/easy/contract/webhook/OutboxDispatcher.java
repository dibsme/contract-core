package kr.go.easy.contract.webhook;

import kr.go.easy.contract.domain.tenant.Tenant;
import kr.go.easy.contract.domain.tenant.TenantRepository;
import kr.go.easy.contract.domain.webhook.OutboxEvent;
import kr.go.easy.contract.domain.webhook.OutboxRepository;
import kr.go.easy.contract.global.crypto.HmacSigner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
public class OutboxDispatcher {

    private static final Logger log = LoggerFactory.getLogger(OutboxDispatcher.class);

    private final OutboxRepository outbox;
    private final TenantRepository tenants;
    private final RestTemplate restTemplate;

    @Autowired
    public OutboxDispatcher(OutboxRepository outbox, TenantRepository tenants, RestTemplateBuilder restTemplateBuilder) {
        this(outbox, tenants, restTemplateBuilder
                .setConnectTimeout(Duration.ofSeconds(5))
                .setReadTimeout(Duration.ofSeconds(10))
                .build());
    }

    public OutboxDispatcher(OutboxRepository outbox, TenantRepository tenants, RestTemplate restTemplate) {
        this.outbox = outbox;
        this.tenants = tenants;
        this.restTemplate = restTemplate;
    }

    @Transactional
    public void dispatchDue() {
        Instant now = Instant.now();
        List<OutboxEvent> due = outbox.findByStatusAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
                "PENDING", now, PageRequest.of(0, 20));
        for (OutboxEvent event : due) {
            Tenant tenant = tenants.findById(event.getTenantId()).orElse(null);
            if (tenant == null || tenant.getWebhookUrl() == null || tenant.getWebhookUrl().isBlank()) {
                event.recordFailure(now);
                outbox.save(event);
                continue;
            }
            try {
                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.APPLICATION_JSON);
                headers.set("X-Core-Event-Id", event.getEventId().toString());
                if (tenant.getWebhookSecret() != null && !tenant.getWebhookSecret().isBlank()) {
                    headers.set("X-Core-Signature", HmacSigner.sign(tenant.getWebhookSecret(), event.getPayload()));
                }
                restTemplate.postForEntity(tenant.getWebhookUrl(), new HttpEntity<>(event.getPayload(), headers), Void.class);
                event.markSent();
                outbox.save(event);
                log.info("Dispatched outbox eventId={} type={} tenant={}",
                        event.getEventId(), event.getEventType(), event.getTenantId());
            } catch (RestClientException exception) {
                event.recordFailure(now);
                outbox.save(event);
                log.warn("Outbox delivery failed eventId={} attempt={}", event.getEventId(), event.getAttemptCount());
            }
        }
    }
}

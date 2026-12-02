package kr.go.easy.contract.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import kr.go.easy.contract.domain.tenant.Tenant;
import kr.go.easy.contract.domain.tenant.TenantRepository;
import kr.go.easy.contract.domain.webhook.OutboxEvent;
import kr.go.easy.contract.domain.webhook.OutboxRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class OutboxWriter {

    private final OutboxRepository outbox;
    private final TenantRepository tenants;
    private final ObjectMapper objectMapper;

    public OutboxWriter(OutboxRepository outbox, TenantRepository tenants, ObjectMapper objectMapper) {
        this.outbox = outbox;
        this.tenants = tenants;
        this.objectMapper = objectMapper;
    }

    public void enqueue(String tenantId, UUID contractId, String eventType, Map<String, Object> extra) {
        UUID eventId = UUID.randomUUID();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("eventId", eventId.toString());
        body.put("eventType", eventType);
        body.put("tenantId", tenantId);
        body.put("contractId", contractId.toString());
        body.put("occurredAt", Instant.now().toString());
        if (extra != null) {
            body.putAll(extra);
        }
        String payload;
        try {
            payload = objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("failed to serialize outbox payload", exception);
        }
        String status = tenants.findById(tenantId)
                .map(Tenant::getWebhookUrl)
                .filter(url -> url != null && !url.isBlank())
                .map(url -> "PENDING")
                .orElse("SKIPPED");
        outbox.save(OutboxEvent.create(eventId, tenantId, contractId, eventType, payload, status));
    }
}

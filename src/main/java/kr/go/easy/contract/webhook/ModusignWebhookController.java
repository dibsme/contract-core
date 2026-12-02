package kr.go.easy.contract.webhook;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import kr.go.easy.contract.domain.webhook.WebhookInbox;
import kr.go.easy.contract.domain.webhook.WebhookInboxRepository;
import kr.go.easy.contract.service.ContractEngine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@RestController
public class ModusignWebhookController {

    private final WebhookInboxRepository inbox;
    private final ContractEngine engine;
    private final String webhookToken;

    public ModusignWebhookController(WebhookInboxRepository inbox,
                                     ContractEngine engine,
                                     @Value("${contract.modusign.webhook-token:}") String webhookToken) {
        if (webhookToken == null || webhookToken.isBlank()) {
            throw new IllegalStateException("contract.modusign.webhook-token must be configured");
        }
        this.inbox = inbox;
        this.engine = engine;
        this.webhookToken = webhookToken;
    }

    @PostMapping("/webhook/modusign")
    @Transactional
    public ResponseEntity<Void> receive(
            @RequestHeader(value = "X-Modusign-Token", required = false) String token,
            @Valid @RequestBody WebhookPayload payload) {
        if (token == null || !MessageDigest.isEqual(
                webhookToken.getBytes(StandardCharsets.UTF_8),
                token.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (inbox.existsById(payload.eventId())) {
            return ResponseEntity.ok().build();
        }
        WebhookInbox entry = inbox.saveAndFlush(new WebhookInbox(payload.eventId(), payload.documentId()));
        engine.onProviderEvent(payload.documentId());
        entry.markProcessed();
        return ResponseEntity.ok().build();
    }

    public record WebhookPayload(@NotBlank String documentId, @NotBlank String eventId) {
    }
}

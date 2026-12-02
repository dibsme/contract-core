package kr.go.easy.contract.domain.webhook;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "webhook_inbox")
@Getter
@NoArgsConstructor
public class WebhookInbox {

    @Id
    @Column(name = "event_id", length = 100)
    private String eventId;

    @Column(name = "document_id", nullable = false, length = 100)
    private String documentId;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    public WebhookInbox(String eventId, String documentId) {
        this.eventId = eventId;
        this.documentId = documentId;
        this.receivedAt = Instant.now();
    }

    public void markProcessed() {
        this.processedAt = Instant.now();
    }
}

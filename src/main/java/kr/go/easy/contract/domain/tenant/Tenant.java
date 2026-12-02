package kr.go.easy.contract.domain.tenant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "tenant")
@Getter
@NoArgsConstructor
public class Tenant {

    @Id
    @Column(name = "tenant_id", length = 50)
    private String tenantId;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "webhook_url", length = 500)
    private String webhookUrl;

    @Column(name = "webhook_secret", length = 255)
    private String webhookSecret;

    @Enumerated(EnumType.STRING)
    @Column(name = "notification_type", nullable = false, length = 30)
    private NotificationType notificationType;

    @Column(name = "api_key", nullable = false, unique = true, length = 100)
    private String apiKey;

    @Column(name = "iframe_allowed", nullable = false)
    private boolean iframeAllowed;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public Tenant(String tenantId, String name, NotificationType notificationType, String apiKey) {
        this.tenantId = tenantId;
        this.name = name;
        this.notificationType = notificationType;
        this.apiKey = apiKey;
        this.iframeAllowed = false;
        this.active = true;
        this.createdAt = Instant.now();
    }

    public void configureWebhook(String webhookUrl, String webhookSecret) {
        this.webhookUrl = webhookUrl;
        this.webhookSecret = webhookSecret;
    }

    public void allowIframe(boolean iframeAllowed) {
        this.iframeAllowed = iframeAllowed;
    }
}

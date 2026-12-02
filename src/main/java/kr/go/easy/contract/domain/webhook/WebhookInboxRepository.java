package kr.go.easy.contract.domain.webhook;

import org.springframework.data.jpa.repository.JpaRepository;

public interface WebhookInboxRepository extends JpaRepository<WebhookInbox, String> {
}

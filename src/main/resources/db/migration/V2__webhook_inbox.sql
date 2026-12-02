CREATE TABLE webhook_inbox (
    event_id VARCHAR(100) PRIMARY KEY,
    document_id VARCHAR(100) NOT NULL,
    received_at TIMESTAMP WITH TIME ZONE NOT NULL,
    processed_at TIMESTAMP WITH TIME ZONE
);

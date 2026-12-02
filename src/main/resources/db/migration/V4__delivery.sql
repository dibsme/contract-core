CREATE TABLE artifact (
    artifact_id VARCHAR(36) PRIMARY KEY,
    contract_id VARCHAR(36) NOT NULL REFERENCES contract(contract_id),
    kind VARCHAR(30) NOT NULL,
    sha256 VARCHAR(64) NOT NULL,
    stored_path VARCHAR(500) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE delivery (
    delivery_id VARCHAR(36) PRIMARY KEY,
    contract_id VARCHAR(36) NOT NULL REFERENCES contract(contract_id),
    status VARCHAR(30) NOT NULL,
    notified_at TIMESTAMP WITH TIME ZONE,
    received_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE delivery_attempt (
    attempt_id VARCHAR(36) PRIMARY KEY,
    delivery_id VARCHAR(36) NOT NULL REFERENCES delivery(delivery_id),
    channel VARCHAR(30) NOT NULL,
    outcome VARCHAR(30) NOT NULL,
    detail VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

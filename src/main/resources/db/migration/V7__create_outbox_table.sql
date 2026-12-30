-- OutboxEvent is a JPA entity and must exist before Hibernate validate runs.
CREATE TABLE IF NOT EXISTS outbox (
    id BIGSERIAL PRIMARY KEY,
    topic VARCHAR(255),
    event_key VARCHAR(255),
    payload TEXT,
    status VARCHAR(255),
    created_at TIMESTAMP WITHOUT TIME ZONE,
    processed_at TIMESTAMP WITHOUT TIME ZONE
);

CREATE INDEX IF NOT EXISTS idx_outbox_status_created_at
    ON outbox(status, created_at);

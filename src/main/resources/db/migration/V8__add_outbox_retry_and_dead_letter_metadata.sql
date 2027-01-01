ALTER TABLE outbox
    ADD COLUMN IF NOT EXISTS retry_count INTEGER NOT NULL DEFAULT 0;

ALTER TABLE outbox
    ADD COLUMN IF NOT EXISTS max_retries INTEGER NOT NULL DEFAULT 5;

ALTER TABLE outbox
    ADD COLUMN IF NOT EXISTS next_attempt_at TIMESTAMP WITHOUT TIME ZONE;

ALTER TABLE outbox
    ADD COLUMN IF NOT EXISTS error_message TEXT;

UPDATE outbox
SET status = 'PENDING',
    next_attempt_at = CURRENT_TIMESTAMP
WHERE status = 'FAILED';

CREATE INDEX IF NOT EXISTS idx_outbox_status_next_attempt
    ON outbox(status, next_attempt_at, created_at);

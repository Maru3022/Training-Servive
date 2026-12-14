-- Reliable outbox delivery and transactional inbox deduplication.
-- V6 deliberately follows the local V5 migration slot: existing worktrees may
-- already have V5__add_outbox_max_retries_and_last_error.sql staged.

ALTER TABLE outbox ADD COLUMN IF NOT EXISTS retry_count INTEGER NOT NULL DEFAULT 0;
ALTER TABLE outbox ADD COLUMN IF NOT EXISTS max_retries INTEGER NOT NULL DEFAULT 5;
ALTER TABLE outbox ADD COLUMN IF NOT EXISTS next_retry_at TIMESTAMP WITHOUT TIME ZONE;
ALTER TABLE outbox ADD COLUMN IF NOT EXISTS last_error TEXT;
ALTER TABLE outbox ADD COLUMN IF NOT EXISTS locked_until TIMESTAMP WITHOUT TIME ZONE;
ALTER TABLE outbox ADD COLUMN IF NOT EXISTS claim_token VARCHAR(36);

UPDATE outbox SET retry_count = 0 WHERE retry_count IS NULL;
UPDATE outbox SET max_retries = 5 WHERE max_retries IS NULL OR max_retries < 1;
UPDATE outbox SET status = 'PENDING' WHERE status IS NULL;

UPDATE outbox
SET status = 'DEAD',
    next_retry_at = NULL,
    locked_until = NULL,
    claim_token = NULL
WHERE status = 'FAILED'
  AND retry_count >= max_retries;

UPDATE outbox
SET status = 'RETRY_WAIT',
    next_retry_at = COALESCE(next_retry_at, CURRENT_TIMESTAMP),
    locked_until = NULL,
    claim_token = NULL
WHERE status = 'FAILED';

CREATE TABLE IF NOT EXISTS inbox (
    event_id VARCHAR(128) PRIMARY KEY,
    topic VARCHAR(255) NOT NULL,
    processed_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_outbox_claimable
    ON outbox(status, next_retry_at, locked_until, created_at, id);

CREATE INDEX IF NOT EXISTS idx_inbox_topic_processed_at
    ON inbox(topic, processed_at);

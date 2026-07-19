BEGIN;

SELECT pg_advisory_xact_lock(hashtext('rooted:003_outbox_retry_and_retention'));

ALTER TABLE outbox_events
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS next_attempt_at TIMESTAMP;

UPDATE outbox_events
SET updated_at = COALESCE(sent_at, processing_at, created_at, CURRENT_TIMESTAMP)
WHERE updated_at IS NULL;

UPDATE outbox_events
SET next_attempt_at = COALESCE(processing_at, created_at, CURRENT_TIMESTAMP)
WHERE status = 'PENDING'
  AND next_attempt_at IS NULL;

ALTER TABLE outbox_events
    ALTER COLUMN updated_at SET DEFAULT CURRENT_TIMESTAMP,
    ALTER COLUMN updated_at SET NOT NULL;

CREATE INDEX IF NOT EXISTS idx_outbox_pending_due
    ON outbox_events (next_attempt_at, created_at)
    WHERE status = 'PENDING';

CREATE INDEX IF NOT EXISTS idx_outbox_processing_lease
    ON outbox_events (processing_at)
    WHERE status = 'PROCESSING';

CREATE INDEX IF NOT EXISTS idx_outbox_sent_retention
    ON outbox_events (sent_at)
    WHERE status = 'SENT';

CREATE INDEX IF NOT EXISTS idx_outbox_failed_retention
    ON outbox_events (updated_at)
    WHERE status = 'FAILED';

CREATE INDEX IF NOT EXISTS idx_consumer_events_processed_retention
    ON consumer_events (updated_at)
    WHERE status = 'PROCESSED';

COMMIT;

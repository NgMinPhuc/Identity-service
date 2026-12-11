ALTER TABLE outbox_events ADD COLUMN retry_count INT NOT NULL DEFAULT 0;
ALTER TABLE outbox_events ADD COLUMN next_retry_at TIMESTAMP DEFAULT NULL;

CREATE INDEX idx_outbox_relay ON outbox_events(status, next_retry_at)
    WHERE status IN ('PENDING', 'FAILED');

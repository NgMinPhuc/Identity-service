-- Fix L4: Ensure timestamps are timezone-aware (consistent with init_schema)
ALTER TABLE outbox_events 
    ALTER COLUMN created_at TYPE TIMESTAMP WITH TIME ZONE 
        USING created_at AT TIME ZONE 'UTC',
    ALTER COLUMN next_retry_at TYPE TIMESTAMP WITH TIME ZONE 
        USING next_retry_at AT TIME ZONE 'UTC';

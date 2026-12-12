CREATE TABLE hero_beta_review_notification_inbox (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL UNIQUE,
    payload JSONB NOT NULL,
    status VARCHAR(50) NOT NULL CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED')),
    attempt_count INTEGER NOT NULL DEFAULT 0,
    error_message VARCHAR(1000),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    last_attempt_at TIMESTAMP WITH TIME ZONE,
    next_retry_at TIMESTAMP WITH TIME ZONE,
    processed_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_hero_beta_review_due
    ON hero_beta_review_notification_inbox (next_retry_at, event_id)
    WHERE next_retry_at IS NOT NULL;

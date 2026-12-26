ALTER TABLE transaction_events
    DROP CONSTRAINT transaction_events_status_check,
    ALTER COLUMN transaction_date DROP NOT NULL,
    ADD COLUMN expected_date DATE;

-- V4 reserved SCHEDULED and CANCELLED. Only posted events were created by the app.
UPDATE transaction_events
SET status = CASE WHEN status = 'SCHEDULED' THEN 'UPCOMING' ELSE status END,
    expected_date = transaction_date, transaction_date = NULL
WHERE status IN ('SCHEDULED', 'PENDING', 'CANCELLED');

ALTER TABLE transaction_events
    ADD CONSTRAINT transaction_events_status_check
        CHECK (status IN ('UPCOMING', 'PENDING', 'POSTED', 'CANCELLED', 'VOIDED')),
    ADD CONSTRAINT transaction_dates_check CHECK (
        (transaction_date IS NOT NULL) = (status IN ('POSTED', 'VOIDED'))
        AND (status <> 'UPCOMING' OR expected_date IS NOT NULL)
    );

CREATE INDEX ix_transaction_activity ON transaction_events
    (user_id, COALESCE(transaction_date, expected_date, (created_at AT TIME ZONE 'UTC')::date) DESC, id DESC);

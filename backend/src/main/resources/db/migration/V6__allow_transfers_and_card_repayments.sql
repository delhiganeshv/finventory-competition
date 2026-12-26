ALTER TABLE transaction_events
    DROP CONSTRAINT transaction_events_kind_check,
    DROP CONSTRAINT transaction_events_check,
    ADD CONSTRAINT transaction_events_kind_check
        CHECK (kind IN ('OPENING_BALANCE', 'INCOME', 'EXPENSE', 'TRANSFER', 'CREDIT_CARD_REPAYMENT')),
    ADD CONSTRAINT transaction_events_classification_check CHECK (
        (kind = 'OPENING_BALANCE' AND category_id IS NULL)
        OR (kind IN ('INCOME', 'EXPENSE') AND amount > 0 AND category_id IS NOT NULL)
        OR (kind IN ('TRANSFER', 'CREDIT_CARD_REPAYMENT') AND amount > 0 AND category_id IS NULL)
    );

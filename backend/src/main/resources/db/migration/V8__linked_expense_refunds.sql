ALTER TABLE transaction_events
    DROP CONSTRAINT transaction_events_kind_check,
    DROP CONSTRAINT transaction_events_classification_check,
    DROP CONSTRAINT transaction_events_user_id_category_id_kind_fkey,
    ADD COLUMN original_expense_id BIGINT,
    ADD FOREIGN KEY (user_id, original_expense_id) REFERENCES transaction_events(user_id, id),
    ADD CONSTRAINT refund_link_check CHECK (
        (kind = 'REFUND') = (original_expense_id IS NOT NULL)
        AND (kind <> 'REFUND' OR (status IN ('POSTED', 'VOIDED') AND original_expense_id <> id))
    ),
    ADD CONSTRAINT transaction_events_classification_check CHECK (
        (kind = 'OPENING_BALANCE' AND category_id IS NULL)
        OR (kind IN ('INCOME', 'EXPENSE', 'REFUND') AND amount > 0 AND category_id IS NOT NULL)
        OR (kind IN ('TRANSFER', 'CREDIT_CARD_REPAYMENT') AND amount > 0 AND category_id IS NULL)
    ),
    -- Keep the typed category FK while distinguishing refunds from ordinary expenses.
    ADD COLUMN category_type VARCHAR(32) GENERATED ALWAYS AS
        (CASE WHEN kind = 'REFUND' THEN 'EXPENSE' ELSE kind END) STORED,
    ADD FOREIGN KEY (user_id, category_id, category_type) REFERENCES categories(user_id, id, type);

CREATE INDEX ix_posted_refunds ON transaction_events (user_id, original_expense_id)
    WHERE original_expense_id IS NOT NULL AND status = 'POSTED';

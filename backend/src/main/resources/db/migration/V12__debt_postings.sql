CREATE TABLE debts (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    borrowed BOOLEAN NOT NULL,
    title VARCHAR(80) NOT NULL CHECK (btrim(title) <> ''),
    counterparty VARCHAR(60),
    currency VARCHAR(3) NOT NULL,
    principal NUMERIC(19,4) NOT NULL CHECK (principal > 0 AND principal <> 'NaN'),
    start_date DATE NOT NULL,
    due_date DATE CHECK (due_date >= start_date),
    version BIGINT NOT NULL DEFAULT 0,
    UNIQUE (user_id, id)
);

ALTER TABLE transaction_events
    DROP CONSTRAINT transaction_events_classification_check,
    DROP COLUMN category_type,
    ADD COLUMN debt_id BIGINT,
    ADD COLUMN principal NUMERIC(19,4),
    ADD COLUMN interest NUMERIC(19,4),
    ADD COLUMN cash_interest NUMERIC(19,4),
    ADD FOREIGN KEY (user_id, debt_id) REFERENCES debts(user_id, id),
    ADD COLUMN category_type VARCHAR(32) GENERATED ALWAYS AS
        (CASE WHEN kind IN ('REFUND','REPAY') THEN 'EXPENSE'
              WHEN kind = 'COLLECT' THEN 'INCOME' ELSE kind END) STORED,
    ADD FOREIGN KEY (user_id, category_id, category_type) REFERENCES categories(user_id, id, type),
    ADD CONSTRAINT transaction_events_classification_check CHECK (
        (kind = 'OPENING_BALANCE' AND category_id IS NULL)
        OR (kind IN ('INCOME', 'EXPENSE', 'REFUND') AND amount > 0 AND category_id IS NOT NULL)
        OR (kind IN ('TRANSFER', 'CREDIT_CARD_REPAYMENT', 'BUY', 'SELL') AND amount > 0 AND category_id IS NULL)
        OR (kind IN ('BORROW','LEND','REPAY','COLLECT') AND amount > 0 AND status IN ('POSTED','VOIDED')
            AND applied_rate IS NOT NULL AND principal IS NOT NULL AND principal >= 0
            AND interest IS NOT NULL AND interest >= 0 AND principal + interest > 0
            AND cash_interest IS NOT NULL AND cash_interest BETWEEN 0 AND amount
            AND (cash_interest > 0) = (category_id IS NOT NULL)
            AND (interest > 0) = (cash_interest > 0)
            AND (principal > 0) = (amount > cash_interest)
            AND (kind IN ('REPAY','COLLECT') OR interest = 0))
    ),
    ADD CHECK ((kind IN ('BORROW','LEND','REPAY','COLLECT')) = (debt_id IS NOT NULL)),
    ADD CHECK (debt_id IS NOT NULL OR (principal IS NULL AND interest IS NULL AND cash_interest IS NULL));

CREATE UNIQUE INDEX debt_origin ON transaction_events (debt_id) WHERE kind IN ('BORROW','LEND');
CREATE INDEX debt_history ON transaction_events (user_id, debt_id, transaction_date, id) WHERE debt_id IS NOT NULL;

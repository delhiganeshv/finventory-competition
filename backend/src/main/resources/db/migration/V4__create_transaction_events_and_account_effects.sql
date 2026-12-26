CREATE TABLE transaction_events (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    kind VARCHAR(32) NOT NULL CHECK (kind IN ('OPENING_BALANCE', 'INCOME', 'EXPENSE')),
    status VARCHAR(16) NOT NULL CHECK (status IN ('POSTED', 'PENDING', 'SCHEDULED', 'CANCELLED', 'VOIDED')),
    amount NUMERIC(19,4) NOT NULL CHECK (amount >= 0 AND amount <> 'NaN'),
    currency VARCHAR(3) NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    transaction_date DATE NOT NULL,
    title TEXT,
    category_id BIGINT,
    notes TEXT,
    operation_id UUID NOT NULL,
    request_fingerprint TEXT NOT NULL CHECK (btrim(request_fingerprint) <> ''),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (user_id, operation_id),
    UNIQUE (user_id, id),
    FOREIGN KEY (user_id, category_id, kind) REFERENCES categories(user_id, id, type),
    CHECK ((kind = 'OPENING_BALANCE' AND category_id IS NULL)
        OR (kind IN ('INCOME', 'EXPENSE') AND amount > 0 AND category_id IS NOT NULL))
);

CREATE TRIGGER events_creation_request BEFORE UPDATE OF user_id, operation_id, request_fingerprint
    ON transaction_events FOR EACH ROW EXECUTE FUNCTION protect_creation_request();

CREATE INDEX ix_transaction_history ON transaction_events (user_id, transaction_date DESC, id DESC);

CREATE TABLE account_effects (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL,
    transaction_id BIGINT NOT NULL,
    account_id BIGINT NOT NULL,
    signed_amount NUMERIC(19,4) NOT NULL CHECK (signed_amount <> 'NaN'),
    currency VARCHAR(3) NOT NULL,
    FOREIGN KEY (user_id, transaction_id) REFERENCES transaction_events(user_id, id),
    FOREIGN KEY (user_id, account_id, currency) REFERENCES accounts(user_id, id, currency),
    UNIQUE (transaction_id, account_id)
);

CREATE INDEX ix_account_effects_balance ON account_effects (user_id, account_id, transaction_id);

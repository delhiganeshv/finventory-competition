CREATE TABLE recurring_rules (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    operation_id UUID NOT NULL,
    request_fingerprint TEXT NOT NULL,
    UNIQUE (user_id, operation_id),
    title TEXT NOT NULL,
    kind VARCHAR(16) NOT NULL CHECK (kind IN ('INCOME','EXPENSE','TRANSFER')),
    account_id BIGINT NOT NULL,
    currency VARCHAR(3) NOT NULL,
    destination_id BIGINT,
    destination_currency VARCHAR(3),
    category_id BIGINT,
    amount NUMERIC(19,4) NOT NULL CHECK (amount > 0 AND amount <> 'NaN'),
    start_date DATE NOT NULL,
    end_date DATE CHECK (end_date >= start_date),
    frequency VARCHAR(10) NOT NULL CHECK (frequency IN ('DAILY','WEEKLY','MONTHLY','YEARLY')),
    next_date DATE,
    last_date DATE,
    automatic BOOLEAN NOT NULL DEFAULT FALSE,
    state VARCHAR(10) NOT NULL CHECK (state IN ('ACTIVE','PAUSED','COMPLETED')),
    version BIGINT NOT NULL DEFAULT 0,
    problem TEXT,
    retry_at TIMESTAMPTZ,
    UNIQUE (user_id, id),
    FOREIGN KEY (user_id, account_id, currency) REFERENCES accounts(user_id, id, currency),
    FOREIGN KEY (user_id, destination_id, destination_currency) REFERENCES accounts(user_id, id, currency),
    FOREIGN KEY (user_id, category_id, kind) REFERENCES categories(user_id, id, type),
    CHECK ((kind = 'TRANSFER') = (destination_id IS NOT NULL)),
    CHECK ((kind = 'TRANSFER') = (category_id IS NULL)),
    CHECK ((destination_id IS NULL) = (destination_currency IS NULL)),
    CHECK (account_id <> destination_id),
    CHECK ((state = 'COMPLETED') = (next_date IS NULL)),
    CHECK (next_date >= start_date AND next_date <= end_date AND next_date > last_date)
);

CREATE INDEX recurring_due ON recurring_rules(next_date, id) WHERE state = 'ACTIVE';

ALTER TABLE transaction_events
    ADD COLUMN rule_id BIGINT,
    ADD COLUMN scheduled_date DATE,
    ADD COLUMN posting_issue TEXT,
    ADD CHECK ((rule_id IS NULL) = (scheduled_date IS NULL)),
    ADD FOREIGN KEY (user_id, rule_id) REFERENCES recurring_rules(user_id, id),
    ADD UNIQUE (user_id, rule_id, scheduled_date);

ALTER TABLE user_preferences
    ADD COLUMN lead_days INTEGER NOT NULL DEFAULT 3 CHECK (lead_days BETWEEN 0 AND 90),
    ADD COLUMN budget_percent INTEGER NOT NULL DEFAULT 80 CHECK (budget_percent BETWEEN 1 AND 100),
    ADD COLUMN reminder_check TIMESTAMPTZ;

CREATE TABLE notifications (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    kind TEXT NOT NULL,
    entity_id BIGINT NOT NULL,
    due_date DATE NOT NULL,
    title TEXT NOT NULL,
    message TEXT NOT NULL,
    seen BOOLEAN NOT NULL DEFAULT FALSE,
    dismissed BOOLEAN NOT NULL DEFAULT FALSE,
    UNIQUE (user_id, kind, entity_id, due_date)
);
CREATE INDEX notification_inbox ON notifications(user_id, id DESC) WHERE NOT dismissed;

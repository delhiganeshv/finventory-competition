CREATE TABLE budgets (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    month_start DATE NOT NULL CHECK (extract(day from month_start) = 1),
    category_id BIGINT,
    category_type VARCHAR(16) NOT NULL DEFAULT 'EXPENSE' CHECK (category_type = 'EXPENSE'),
    currency VARCHAR(3) NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    amount NUMERIC(19,4) NOT NULL CHECK (amount > 0 AND amount <> 'NaN'),
    version BIGINT NOT NULL DEFAULT 0,
    FOREIGN KEY (user_id, category_id, category_type) REFERENCES categories(user_id, id, type),
    UNIQUE NULLS NOT DISTINCT (user_id, month_start, category_id)
);

CREATE TABLE savings_goals (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    name TEXT NOT NULL CHECK (btrim(name) <> ''),
    description TEXT,
    currency VARCHAR(3) NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    target NUMERIC(19,4) NOT NULL CHECK (target > 0 AND target <> 'NaN'),
    target_date DATE,
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    version BIGINT NOT NULL DEFAULT 0,
    operation_id UUID NOT NULL,
    request_fingerprint TEXT NOT NULL,
    UNIQUE (user_id, operation_id),
    UNIQUE (user_id, id)
);

CREATE TABLE goal_entries (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL,
    goal_id BIGINT NOT NULL,
    entry_date DATE NOT NULL,
    kind VARCHAR(16) NOT NULL CHECK (kind IN ('CONTRIBUTION', 'WITHDRAWAL')),
    amount NUMERIC(19,4) NOT NULL CHECK (amount > 0 AND amount <> 'NaN'),
    operation_id UUID NOT NULL,
    FOREIGN KEY (user_id, goal_id) REFERENCES savings_goals(user_id, id),
    UNIQUE (user_id, operation_id)
);

CREATE INDEX goal_history ON goal_entries (user_id, goal_id, entry_date DESC, id DESC);

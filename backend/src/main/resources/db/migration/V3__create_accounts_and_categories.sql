CREATE TABLE accounts (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    name TEXT NOT NULL CHECK (btrim(name) <> ''),
    type VARCHAR(32) NOT NULL CHECK (type IN ('BANK', 'CASH', 'WALLET', 'CREDIT_CARD', 'INVESTMENT')),
    currency VARCHAR(3) NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    icon TEXT,
    color TEXT,
    credit_limit NUMERIC(19,4) CHECK (credit_limit IS NULL OR
        (type = 'CREDIT_CARD' AND credit_limit >= 0 AND credit_limit <> 'NaN')),
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    operation_id UUID NOT NULL,
    request_fingerprint TEXT NOT NULL CHECK (btrim(request_fingerprint) <> ''),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (user_id, operation_id),
    UNIQUE (user_id, id, currency)
);

CREATE TABLE categories (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    name TEXT NOT NULL CHECK (btrim(name) <> ''),
    type VARCHAR(16) NOT NULL CHECK (type IN ('INCOME', 'EXPENSE')),
    parent_id BIGINT CHECK (parent_id <> id),
    icon TEXT,
    color TEXT,
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (user_id, id, type),
    FOREIGN KEY (user_id, parent_id, type) REFERENCES categories(user_id, id, type)
);

CREATE UNIQUE INDEX uq_category_name ON categories (user_id, type, parent_id, lower(name)) NULLS NOT DISTINCT;

CREATE FUNCTION protect_creation_request() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    IF (NEW.user_id, NEW.operation_id, NEW.request_fingerprint)
        IS DISTINCT FROM (OLD.user_id, OLD.operation_id, OLD.request_fingerprint) THEN
        RAISE EXCEPTION 'Creation metadata is immutable' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER accounts_creation_request BEFORE UPDATE OF user_id, operation_id, request_fingerprint
    ON accounts FOR EACH ROW EXECUTE FUNCTION protect_creation_request();

CREATE TABLE exchange_rates (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    source VARCHAR(3) NOT NULL,
    target VARCHAR(3) NOT NULL CHECK (target <> source),
    effective_date DATE NOT NULL,
    rate NUMERIC(30,15) NOT NULL CHECK (rate > 0 AND rate <> 'NaN'),
    UNIQUE (user_id, source, target, effective_date)
);

CREATE TABLE investments (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    version BIGINT NOT NULL DEFAULT 0,
    name VARCHAR(80) NOT NULL,
    symbol VARCHAR(20),
    asset_type VARCHAR(20) NOT NULL CHECK (asset_type IN ('STOCK','MUTUAL_FUND','ETF','CRYPTOCURRENCY','BOND','OTHER')),
    currency VARCHAR(3) NOT NULL,
    UNIQUE (user_id, id),
    UNIQUE (user_id, id, currency)
);
CREATE UNIQUE INDEX investment_name ON investments (user_id, lower(name));

CREATE TABLE investment_prices (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL,
    investment_id BIGINT NOT NULL,
    price_date DATE NOT NULL,
    price NUMERIC(27,12) NOT NULL CHECK (price > 0 AND price <> 'NaN'),
    FOREIGN KEY (user_id, investment_id) REFERENCES investments(user_id, id),
    UNIQUE (user_id, investment_id, price_date)
);

ALTER TABLE transaction_events
    DROP CONSTRAINT transaction_events_classification_check,
    ADD COLUMN destination_currency VARCHAR(3),
    ADD COLUMN destination_amount NUMERIC(19,4),
    ADD COLUMN applied_rate NUMERIC(30,15),
    ADD COLUMN reporting_currency VARCHAR(3),
    ADD COLUMN reporting_rate NUMERIC(30,15),
    ADD COLUMN investment_id BIGINT,
    ADD COLUMN asset_currency VARCHAR(3),
    ADD COLUMN quantity NUMERIC(30,12),
    ADD COLUMN unit_price NUMERIC(27,12),
    ADD COLUMN fees NUMERIC(19,4),
    ADD COLUMN trade_amount NUMERIC(19,4),
    ADD FOREIGN KEY (user_id, investment_id, asset_currency) REFERENCES investments(user_id, id, currency),
    ADD CONSTRAINT transaction_events_classification_check CHECK (
        (kind = 'OPENING_BALANCE' AND category_id IS NULL)
        OR (kind IN ('INCOME', 'EXPENSE', 'REFUND') AND amount > 0 AND category_id IS NOT NULL)
        OR (kind IN ('TRANSFER', 'CREDIT_CARD_REPAYMENT', 'BUY', 'SELL') AND amount > 0 AND category_id IS NULL)
    ),
    ADD CHECK (applied_rate IS NULL OR (applied_rate > 0 AND applied_rate <> 'NaN')),
    ADD CHECK (reporting_rate IS NULL OR (reporting_rate > 0 AND reporting_rate <> 'NaN')),
    ADD CHECK ((destination_amount IS NULL AND destination_currency IS NULL)
        OR (kind = 'TRANSFER' AND destination_amount IS NOT NULL AND destination_amount > 0
            AND destination_currency IS NOT NULL AND destination_currency <> currency AND applied_rate IS NOT NULL)),
    ADD CHECK ((kind IN ('BUY','SELL')) = (investment_id IS NOT NULL)),
    ADD CHECK (investment_id IS NULL OR (status IN ('POSTED','VOIDED') AND asset_currency IS NOT NULL
        AND quantity IS NOT NULL AND quantity > 0 AND unit_price IS NOT NULL AND unit_price > 0
        AND fees IS NOT NULL AND fees >= 0 AND trade_amount IS NOT NULL AND trade_amount > 0 AND applied_rate IS NOT NULL));

CREATE INDEX investment_history ON transaction_events (user_id, investment_id, transaction_date, id)
    WHERE investment_id IS NOT NULL;

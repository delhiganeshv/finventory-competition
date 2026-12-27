CREATE TABLE tags (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    name VARCHAR(60) NOT NULL CHECK (name = btrim(name) AND name <> '' AND name !~ '[[:cntrl:]]'),
    UNIQUE (user_id, id)
);

CREATE UNIQUE INDEX ux_tag_name ON tags (user_id, lower(name));

CREATE TABLE transaction_tags (
    user_id BIGINT NOT NULL,
    transaction_id BIGINT NOT NULL,
    tag_id BIGINT NOT NULL,
    PRIMARY KEY (user_id, transaction_id, tag_id),
    FOREIGN KEY (user_id, transaction_id) REFERENCES transaction_events(user_id, id),
    FOREIGN KEY (user_id, tag_id) REFERENCES tags(user_id, id) ON DELETE CASCADE
);

CREATE INDEX ix_tag_transactions ON transaction_tags (user_id, tag_id, transaction_id);
CREATE INDEX ix_transaction_amount ON transaction_events (user_id, amount, id);
CREATE INDEX ix_transaction_created ON transaction_events (user_id, created_at, id);

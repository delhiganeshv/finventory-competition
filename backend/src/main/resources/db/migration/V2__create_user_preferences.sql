CREATE TABLE user_preferences (
    user_id BIGINT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    reporting_currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    timezone VARCHAR(64) NOT NULL DEFAULT 'Asia/Kolkata',
    language VARCHAR(2) NOT NULL DEFAULT 'en' CHECK (language = 'en'),
    locale VARCHAR(5) NOT NULL DEFAULT 'en-IN' CHECK (locale = 'en-IN'),
    appearance VARCHAR(6) NOT NULL DEFAULT 'SYSTEM' CHECK (appearance IN ('SYSTEM', 'LIGHT', 'DARK')),
    accent VARCHAR(7) NOT NULL DEFAULT '#005151' CHECK (accent ~ '^#[0-9A-F]{6}$'),
    onboarding_completed BOOLEAN NOT NULL DEFAULT FALSE
);

INSERT INTO user_preferences (user_id) SELECT id FROM users;

ALTER TABLE user_preferences ADD COLUMN categories_initialized BOOLEAN NOT NULL DEFAULT FALSE;

-- Claim the owner's marker and insert the defaults in one atomic statement.
CREATE FUNCTION initialize_categories(owner_id BIGINT) RETURNS BIGINT LANGUAGE SQL AS $$
    WITH claimed AS (
        UPDATE user_preferences SET categories_initialized = TRUE
        WHERE user_id = owner_id AND NOT categories_initialized
        RETURNING user_id
    ), seeded AS (
        INSERT INTO categories (user_id, type, name, icon, color)
        SELECT user_id, type, name, icon, color
        FROM claimed CROSS JOIN (VALUES
            ('INCOME', 'Salary', 'briefcase', '#005151'),
            ('INCOME', 'Business', 'building', '#316F9A'),
            ('INCOME', 'Freelance', 'laptop', '#77589B'),
            ('INCOME', 'Interest', 'percent', '#297456'),
            ('INCOME', 'Gifts', 'gift', '#BD505E'),
            ('INCOME', 'Other income', 'wallet', '#427271'),
            ('EXPENSE', 'Food & Dining', 'utensils', '#B45831'),
            ('EXPENSE', 'Groceries', 'basket', '#297456'),
            ('EXPENSE', 'Transport', 'car', '#316F9A'),
            ('EXPENSE', 'Housing & Utilities', 'house', '#005151'),
            ('EXPENSE', 'Shopping', 'bag', '#77589B'),
            ('EXPENSE', 'Health', 'heart', '#BD505E'),
            ('EXPENSE', 'Education', 'book', '#316F9A'),
            ('EXPENSE', 'Entertainment', 'film', '#92508C'),
            ('EXPENSE', 'Travel', 'plane', '#007884'),
            ('EXPENSE', 'Other expenses', 'tag', '#627177')
        ) AS defaults(type, name, icon, color)
        ON CONFLICT (user_id, type, parent_id, lower(name)) DO NOTHING
        RETURNING id
    )
    SELECT count(*) FROM seeded;
$$;

SELECT initialize_categories(user_id) FROM user_preferences;

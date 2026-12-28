CREATE TABLE csv_imports (
    user_id BIGINT NOT NULL REFERENCES users(id),
    preview CHAR(64) NOT NULL,
    PRIMARY KEY (user_id, preview)
);

-- Match only the unedited onboarding set. No owner-defined category may be removed.
CREATE VIEW starter_categories AS
    SELECT * FROM (VALUES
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
        ) AS defaults(type, name, icon, color);

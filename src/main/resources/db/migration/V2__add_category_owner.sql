-- Variant 2: personal and global categories.
-- user_id IS NULL  -> global category, visible to everyone
-- user_id NOT NULL -> personal category, visible only to its owner
ALTER TABLE categories
    ADD COLUMN user_id BIGINT REFERENCES users (id) ON DELETE CASCADE;

CREATE INDEX idx_categories_user_id ON categories (user_id);

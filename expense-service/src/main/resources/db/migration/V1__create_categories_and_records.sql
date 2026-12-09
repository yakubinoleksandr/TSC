-- user_id columns reference users of the User Service (a different database),
-- so there is intentionally no foreign key to a users table here.
CREATE TABLE categories (
    id      BIGSERIAL    PRIMARY KEY,
    name    VARCHAR(100) NOT NULL,
    user_id BIGINT                      -- NULL = global category, otherwise the owner (personal category)
);

CREATE INDEX idx_categories_user_id ON categories (user_id);

CREATE TABLE records (
    id          BIGSERIAL      PRIMARY KEY,
    user_id     BIGINT         NOT NULL,
    category_id BIGINT         NOT NULL REFERENCES categories (id) ON DELETE CASCADE,
    created_at  TIMESTAMPTZ    NOT NULL,
    amount      NUMERIC(14, 2) NOT NULL CHECK (amount > 0)
);

CREATE INDEX idx_records_user_id ON records (user_id);
CREATE INDEX idx_records_category_id ON records (category_id);

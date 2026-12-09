CREATE TABLE users (
    id   BIGSERIAL    PRIMARY KEY,
    name VARCHAR(100) NOT NULL
);

CREATE TABLE categories (
    id   BIGSERIAL    PRIMARY KEY,
    name VARCHAR(100) NOT NULL
);

CREATE TABLE records (
    id          BIGSERIAL     PRIMARY KEY,
    user_id     BIGINT        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    category_id BIGINT        NOT NULL REFERENCES categories (id) ON DELETE CASCADE,
    created_at  TIMESTAMPTZ   NOT NULL,
    amount      NUMERIC(14, 2) NOT NULL CHECK (amount > 0)
);

CREATE INDEX idx_records_user_id ON records (user_id);
CREATE INDEX idx_records_category_id ON records (category_id);

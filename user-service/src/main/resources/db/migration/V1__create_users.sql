CREATE TABLE users (
    id            BIGSERIAL    PRIMARY KEY,
    name          VARCHAR(100) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role          VARCHAR(20)  NOT NULL DEFAULT 'user',
    CONSTRAINT chk_users_role CHECK (role IN ('user', 'auditor', 'admin'))
);

-- The name is the login, so it must be unique (case-insensitive).
CREATE UNIQUE INDEX uq_users_name_lower ON users (lower(name));

-- Lab 4: authentication and roles.
-- Existing users (created before authentication existed) get an unusable password hash
-- ('!' never matches an Argon2 hash) and the default role 'user'.
ALTER TABLE users ADD COLUMN password_hash VARCHAR(255) NOT NULL DEFAULT '!';
ALTER TABLE users ALTER COLUMN password_hash DROP DEFAULT;

ALTER TABLE users ADD COLUMN role VARCHAR(20) NOT NULL DEFAULT 'user';
ALTER TABLE users ADD CONSTRAINT chk_users_role CHECK (role IN ('user', 'auditor', 'admin'));

-- The name is now the login, so it must be unique (case-insensitive).
UPDATE users
SET name = left(name, 90) || '_' || id
WHERE id NOT IN (SELECT MIN(id) FROM users GROUP BY lower(name));

CREATE UNIQUE INDEX uq_users_name_lower ON users (lower(name));

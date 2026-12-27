-- On a fresh database Flyway runs before Hibernate creates entity tables.
-- Bootstrap the minimum keys so profile/refresh-token migrations can run;
-- Hibernate's ddl-auto=update then adds the remaining mapped columns.
CREATE TABLE IF NOT EXISTS users (
    id UUID PRIMARY KEY
);

CREATE TABLE IF NOT EXISTS trainings (
    id UUID PRIMARY KEY
);

-- V2 skips a missing users table on a fresh install, so ensure this field too.
ALTER TABLE users ADD COLUMN IF NOT EXISTS password_hash VARCHAR(72);
ALTER TABLE users ADD COLUMN IF NOT EXISTS description VARCHAR(500);
ALTER TABLE users ADD COLUMN IF NOT EXISTS birth_date DATE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS avatar_data BYTEA;
ALTER TABLE users ADD COLUMN IF NOT EXISTS avatar_content_type VARCHAR(64);
ALTER TABLE trainings ADD COLUMN IF NOT EXISTS duration_minutes INTEGER;

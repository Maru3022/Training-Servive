-- V0__create_core_training_schema.sql
-- Establish the core tables before V1-V5 add the application-specific
-- cabinets, profile fields, and refresh-token store. Existing installations
-- already baselined at V3 skip this migration; it is for clean databases.

CREATE TABLE IF NOT EXISTS users (
    id UUID PRIMARY KEY,
    username VARCHAR(64) NOT NULL,
    email VARCHAR(128) NOT NULL,
    full_name VARCHAR(128) NOT NULL,
    role VARCHAR(16) NOT NULL,
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uk_users_username UNIQUE (username),
    CONSTRAINT uk_users_email UNIQUE (email)
);

CREATE TABLE IF NOT EXISTS trainings (
    id UUID PRIMARY KEY,
    training_name VARCHAR(128) NOT NULL,
    training_date DATE,
    user_id UUID,
    training_status VARCHAR(16),
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_trainings_user_id ON trainings(user_id);
CREATE INDEX IF NOT EXISTS idx_trainings_training_date ON trainings(training_date);

CREATE TABLE IF NOT EXISTS exercises (
    id UUID PRIMARY KEY,
    name VARCHAR(128) NOT NULL,
    description TEXT,
    muscle_group VARCHAR(16) NOT NULL,
    created_by_user_id UUID,
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS exercise_sets (
    id UUID PRIMARY KEY,
    exercise_id UUID,
    weight INTEGER,
    reps INTEGER,
    order_ INTEGER,
    training_id UUID NOT NULL,
    CONSTRAINT fk_exercise_sets_training
        FOREIGN KEY (training_id) REFERENCES trainings(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_exercise_sets_training_id ON exercise_sets(training_id);

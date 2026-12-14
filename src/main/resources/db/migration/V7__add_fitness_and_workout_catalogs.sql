CREATE TABLE IF NOT EXISTS fitness (
    id UUID PRIMARY KEY,
    name VARCHAR(128) NOT NULL,
    description TEXT,
    category VARCHAR(64) NOT NULL,
    duration_minutes INTEGER,
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    CONSTRAINT chk_fitness_duration_positive
        CHECK (duration_minutes IS NULL OR duration_minutes > 0)
);

CREATE INDEX IF NOT EXISTS idx_fitness_category
    ON fitness(category);

CREATE TABLE IF NOT EXISTS workouts (
    id UUID PRIMARY KEY,
    name VARCHAR(128) NOT NULL,
    description TEXT,
    difficulty_level VARCHAR(32) NOT NULL,
    estimated_calories_burned INTEGER,
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    CONSTRAINT chk_workouts_calories_non_negative
        CHECK (estimated_calories_burned IS NULL OR estimated_calories_burned >= 0)
);

CREATE INDEX IF NOT EXISTS idx_workouts_difficulty_level
    ON workouts(difficulty_level);

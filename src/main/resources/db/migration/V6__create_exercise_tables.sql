-- Complete the JPA schema before switching Hibernate to validate-only mode.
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
    CONSTRAINT fk_exercise_set_training
        FOREIGN KEY (training_id) REFERENCES trainings(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_exercise_sets_training_id
    ON exercise_sets(training_id);

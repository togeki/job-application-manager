-- V6: Create private selection experiences
-- and structured question and answer records.

-- 1. Selection experiences
CREATE TABLE experiences (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    application_id BIGINT NOT NULL,
    selection_stage_id BIGINT NULL,

    title VARCHAR(200) NOT NULL,
    experience_type VARCHAR(30) NOT NULL DEFAULT 'OTHER',
    experienced_at DATE NULL,
    format VARCHAR(30) NULL,
    duration_minutes INT NULL,

    content TEXT NULL,
    reflection TEXT NULL,

    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

    INDEX idx_experiences_application_date
        (application_id, experienced_at, id),

    INDEX idx_experiences_selection_stage
        (selection_stage_id),

    CONSTRAINT fk_experiences_application
        FOREIGN KEY (application_id)
        REFERENCES applications(id)
        ON DELETE RESTRICT,

    CONSTRAINT fk_experiences_selection_stage
        FOREIGN KEY (selection_stage_id)
        REFERENCES selection_stages(id)
        ON DELETE RESTRICT,

    CONSTRAINT chk_experiences_duration
        CHECK (duration_minutes BETWEEN 1 AND 1440)
);


-- 2. Experience questions and answers
CREATE TABLE experience_questions (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    experience_id BIGINT NOT NULL,

    question TEXT NOT NULL,
    answer TEXT NULL,
    sort_order INT NOT NULL,

    CONSTRAINT uk_experience_questions_order
        UNIQUE (experience_id, sort_order),

    CONSTRAINT fk_experience_questions_experience
        FOREIGN KEY (experience_id)
        REFERENCES experiences(id)
        ON DELETE RESTRICT,

    CONSTRAINT chk_experience_questions_order
        CHECK (sort_order >= 1)
);

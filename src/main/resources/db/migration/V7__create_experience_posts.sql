-- V7: Create anonymous selection experience snapshots
-- and independently published question records.

-- 1. Published experience snapshots
CREATE TABLE experience_posts (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    public_id VARCHAR(36) NOT NULL,
    experience_id BIGINT NOT NULL,

    company_name VARCHAR(200) NOT NULL,
    company_name_normalized VARCHAR(200) NOT NULL,
    company_domain VARCHAR(253) NULL,

    position_name VARCHAR(150) NULL,
    recruitment_year SMALLINT NULL,

    title VARCHAR(200) NOT NULL,
    experience_type VARCHAR(30) NOT NULL DEFAULT 'OTHER',
    experienced_month DATE NULL,
    format VARCHAR(30) NULL,
    duration_minutes INT NULL,
    result VARCHAR(30) NULL,

    content TEXT NULL,
    advice TEXT NULL,

    published_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_experience_posts_public_id
        UNIQUE (public_id),

    CONSTRAINT uk_experience_posts_experience
        UNIQUE (experience_id),

    INDEX idx_experience_posts_company_name
        (company_name_normalized, published_at, id),

    INDEX idx_experience_posts_company_domain
        (company_domain, published_at, id),

    CONSTRAINT fk_experience_posts_experience
        FOREIGN KEY (experience_id)
        REFERENCES experiences(id)
        ON DELETE RESTRICT,

    CONSTRAINT chk_experience_posts_type
        CHECK (experience_type IN (
            'INTERVIEW',
            'EXAM',
            'BRIEFING',
            'DOCUMENT',
            'GROUP_DISCUSSION',
            'OTHER'
        )),

    CONSTRAINT chk_experience_posts_format
        CHECK (format IN (
            'ONLINE',
            'ONSITE',
            'WEB_TEST',
            'OTHER'
        )),

    CONSTRAINT chk_experience_posts_duration
        CHECK (duration_minutes BETWEEN 1 AND 1440),

    CONSTRAINT chk_experience_posts_month
        CHECK (DAYOFMONTH(experienced_month) = 1),

    CONSTRAINT chk_experience_posts_result
        CHECK (result IN (
            'PASSED',
            'FAILED',
            'WAITING_RESULT'
        ))
);


-- 2. Independently published questions
CREATE TABLE experience_post_questions (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    post_id BIGINT NOT NULL,

    question TEXT NOT NULL,
    sort_order INT NOT NULL,

    CONSTRAINT uk_experience_post_questions_order
        UNIQUE (post_id, sort_order),

    CONSTRAINT fk_experience_post_questions_post
        FOREIGN KEY (post_id)
        REFERENCES experience_posts(id)
        ON DELETE RESTRICT,

    CONSTRAINT chk_experience_post_questions_order
        CHECK (sort_order >= 1)
);


-- V2: Link schedules and todos to selection stages
-- and support date-only entries.

-- 1. Extend schedules
ALTER TABLE schedules
    ADD COLUMN selection_stage_id BIGINT NULL
        AFTER application_id,

    ADD COLUMN is_date_only TINYINT(1)
        NOT NULL DEFAULT 0
        AFTER end_at,

    ADD INDEX idx_schedules_selection_stage
        (selection_stage_id),

    ADD CONSTRAINT fk_schedules_selection_stage
        FOREIGN KEY (selection_stage_id)
        REFERENCES selection_stages(id)
        ON DELETE RESTRICT;


-- 2. Extend todos
ALTER TABLE todos
    ADD COLUMN selection_stage_id BIGINT NULL
        AFTER application_id,

    ADD COLUMN is_due_date_only TINYINT(1)
        NOT NULL DEFAULT 0
        AFTER due_at,

    ADD INDEX idx_todos_selection_stage
        (selection_stage_id),

    ADD CONSTRAINT fk_todos_selection_stage
        FOREIGN KEY (selection_stage_id)
        REFERENCES selection_stages(id)
        ON DELETE RESTRICT;

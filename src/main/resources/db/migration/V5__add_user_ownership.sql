
-- V5: Add ownership to companies and applications

-- 1. Validate the legacy data ownership assumption
CREATE TEMPORARY TABLE migration_v5_owner_guard (
    valid TINYINT NOT NULL CHECK (valid = 1)
);

INSERT INTO migration_v5_owner_guard (valid)
SELECT CASE
    WHEN (SELECT COUNT(*) FROM users) = 1 THEN 1
    WHEN (SELECT COUNT(*) FROM users) = 0
         AND NOT EXISTS (SELECT 1 FROM companies)
         AND NOT EXISTS (SELECT 1 FROM applications)
    THEN 1
    ELSE 0
END;

DROP TEMPORARY TABLE migration_v5_owner_guard;


-- 2. Add nullable ownership columns
ALTER TABLE companies
    ADD COLUMN user_id BIGINT NULL AFTER id;

ALTER TABLE applications
    ADD COLUMN user_id BIGINT NULL AFTER id;


-- 3. Assign legacy companies to the initial account
UPDATE companies
SET user_id = (
    SELECT id FROM users
);


-- 4. Assign applications to the owner of their company
UPDATE applications a
JOIN companies c ON a.company_id = c.id
SET a.user_id = c.user_id;


-- 5. Enforce company ownership
ALTER TABLE companies

    MODIFY COLUMN user_id BIGINT NOT NULL,

    ADD INDEX idx_companies_user_name
        (user_id, name),

    ADD CONSTRAINT uk_companies_id_user
        UNIQUE (id, user_id),

    ADD CONSTRAINT fk_companies_user
        FOREIGN KEY (user_id)
        REFERENCES users(id)
        ON DELETE RESTRICT;


-- 6. Enforce application ownership
ALTER TABLE applications

    MODIFY COLUMN user_id BIGINT NOT NULL,

    ADD INDEX idx_applications_user_status
        (user_id, status),

    ADD INDEX idx_applications_company_user
        (company_id, user_id),

    ADD CONSTRAINT fk_applications_user
        FOREIGN KEY (user_id)
        REFERENCES users(id)
        ON DELETE RESTRICT,

    ADD CONSTRAINT fk_applications_company_owner
        FOREIGN KEY (company_id, user_id)
        REFERENCES companies(id, user_id)
        ON DELETE RESTRICT;

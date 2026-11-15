CREATE TABLE `companies` (
  `id` bigint PRIMARY KEY AUTO_INCREMENT,
  `name` varchar(200) NOT NULL,
  `industry` varchar(100),
  `website_url` varchar(2048),
  `created_at` datetime NOT NULL DEFAULT (CURRENT_TIMESTAMP),
  `updated_at` datetime NOT NULL DEFAULT (CURRENT_TIMESTAMP)
);

CREATE TABLE `applications` (
  `id` bigint PRIMARY KEY AUTO_INCREMENT,
  `company_id` bigint NOT NULL,
  `position_name` varchar(150) NOT NULL,
  `recruitment_year` smallint,
  `job_posting_url` varchar(2048),
  `status` varchar(30) NOT NULL DEFAULT 'CONSIDERING',
  `applied_at` date,
  `created_at` datetime NOT NULL DEFAULT (CURRENT_TIMESTAMP),
  `updated_at` datetime NOT NULL DEFAULT (CURRENT_TIMESTAMP)
);

CREATE TABLE `selection_stages` (
  `id` bigint PRIMARY KEY AUTO_INCREMENT,
  `application_id` bigint NOT NULL,
  `stage_name` varchar(100) NOT NULL,
  `sort_order` int NOT NULL,
  `status` varchar(30) NOT NULL DEFAULT 'PENDING',
  `result_at` datetime,
  `remarks` text
);

CREATE TABLE `notes` (
  `id` bigint PRIMARY KEY AUTO_INCREMENT,
  `application_id` bigint NOT NULL,
  `title` varchar(200) NOT NULL,
  `content` text COMMENT 'Can be empty for photo-only notes',
  `created_at` datetime NOT NULL DEFAULT (CURRENT_TIMESTAMP),
  `updated_at` datetime NOT NULL DEFAULT (CURRENT_TIMESTAMP)
);

CREATE TABLE `attachments` (
  `id` bigint PRIMARY KEY AUTO_INCREMENT,
  `application_id` bigint NOT NULL,
  `note_id` bigint COMMENT 'Optional: attachment may belong to a note',
  `original_filename` varchar(255) NOT NULL,
  `object_key` varchar(500) UNIQUE NOT NULL,
  `content_type` varchar(100) NOT NULL,
  `size_bytes` bigint NOT NULL,
  `uploaded_at` datetime NOT NULL DEFAULT (CURRENT_TIMESTAMP)
);

CREATE TABLE `schedules` (
  `id` bigint PRIMARY KEY AUTO_INCREMENT,
  `application_id` bigint NOT NULL,
  `title` varchar(200) NOT NULL,
  `event_type` varchar(30) NOT NULL,
  `start_at` datetime NOT NULL,
  `end_at` datetime,
  `meeting_url` varchar(2048),
  `location` varchar(255),
  `created_at` datetime NOT NULL DEFAULT (CURRENT_TIMESTAMP)
);

CREATE TABLE `todos` (
  `id` bigint PRIMARY KEY AUTO_INCREMENT,
  `application_id` bigint NOT NULL,
  `title` varchar(200) NOT NULL,
  `description` text,
  `due_at` datetime,
  `is_completed` boolean NOT NULL DEFAULT false,
  `completed_at` datetime,
  `created_at` datetime NOT NULL DEFAULT (CURRENT_TIMESTAMP)
);

CREATE INDEX `idx_company_name` ON `companies` (`name`);

CREATE INDEX `applications_index_1` ON `applications` (`company_id`);

CREATE INDEX `applications_index_2` ON `applications` (`status`);

CREATE INDEX `idx_stage_order` ON `selection_stages` (`application_id`, `sort_order`);

CREATE INDEX `notes_index_4` ON `notes` (`application_id`);

CREATE INDEX `attachments_index_5` ON `attachments` (`application_id`);

CREATE INDEX `attachments_index_6` ON `attachments` (`note_id`);

CREATE INDEX `schedules_index_7` ON `schedules` (`application_id`);

CREATE INDEX `schedules_index_8` ON `schedules` (`start_at`);

CREATE INDEX `todos_index_9` ON `todos` (`application_id`);

CREATE INDEX `todos_index_10` ON `todos` (`due_at`);

ALTER TABLE `applications` ADD FOREIGN KEY (`company_id`) REFERENCES `companies` (`id`) ON DELETE RESTRICT;

ALTER TABLE `selection_stages` ADD FOREIGN KEY (`application_id`) REFERENCES `applications` (`id`) ON DELETE RESTRICT;

ALTER TABLE `notes` ADD FOREIGN KEY (`application_id`) REFERENCES `applications` (`id`) ON DELETE RESTRICT;

ALTER TABLE `attachments` ADD FOREIGN KEY (`application_id`) REFERENCES `applications` (`id`) ON DELETE RESTRICT;

ALTER TABLE `attachments` ADD FOREIGN KEY (`note_id`) REFERENCES `notes` (`id`) ON DELETE SET NULL;

ALTER TABLE `schedules` ADD FOREIGN KEY (`application_id`) REFERENCES `applications` (`id`) ON DELETE RESTRICT;

ALTER TABLE `todos` ADD FOREIGN KEY (`application_id`) REFERENCES `applications` (`id`) ON DELETE RESTRICT;

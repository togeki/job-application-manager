
-- V3: Create user accounts for authentication

CREATE TABLE users (

    id BIGINT PRIMARY KEY AUTO_INCREMENT,

    email VARCHAR(254) NOT NULL,

    password_hash VARCHAR(255) NOT NULL,

    display_name VARCHAR(100) NOT NULL,

    role VARCHAR(30) NOT NULL DEFAULT 'USER',

    created_at DATETIME NOT NULL
        DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_users_email UNIQUE (email)

);

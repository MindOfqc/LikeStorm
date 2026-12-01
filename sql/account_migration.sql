-- Run once against an existing thumb_db database.
ALTER TABLE user ADD COLUMN email VARCHAR(254) NULL, ADD COLUMN passwordHash VARCHAR(100) NULL, ADD COLUMN role VARCHAR(16) NOT NULL DEFAULT 'USER', ADD UNIQUE KEY uk_user_email (email);
CREATE TABLE IF NOT EXISTS login_event (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, userId BIGINT NOT NULL, ip VARCHAR(45) NOT NULL,
 location VARCHAR(128) NOT NULL DEFAULT '未知', createdAt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 INDEX idx_login_event_created (createdAt), INDEX idx_login_event_user (userId)
);
CREATE TABLE IF NOT EXISTS chat_message (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, userId BIGINT NOT NULL, content VARCHAR(1000) NOT NULL,
 createdAt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, INDEX idx_chat_created (createdAt)
);

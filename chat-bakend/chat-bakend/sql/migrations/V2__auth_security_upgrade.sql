-- NexusChat V2 Migration: Authentication & Account Security Upgrade (MySQL 8.0+)
-- Non-destructive migration for EXISTING databases (preserves all users, chats, and relationships).
--
-- Usage:
--   mysql -u <user> -p chat_app < chat-bakend/chat-bakend/sql/migrations/V2__auth_security_upgrade.sql
--
-- Notes:
-- - Existing users default to account_status='ACTIVE', totp_enabled=0, phone_verified=0,
--   token_version=0 so they are NOT locked out of ordinary login/chat access.
-- - New email and phone_number columns are nullable for existing rows (MySQL InnoDB UNIQUE
--   constraints allow multiple NULL values) and strictly unique once populated.
-- - Review existing schema before running if any column or constraint already exists.

ALTER TABLE `user_en`
    ADD COLUMN `email` VARCHAR(255) DEFAULT NULL,
    ADD COLUMN `phone_number` VARCHAR(20) DEFAULT NULL,
    ADD COLUMN `phone_verified` BIT(1) NOT NULL DEFAULT b'0',
    ADD COLUMN `account_status` ENUM('ACTIVE', 'PENDING_TOTP') NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN `totp_enabled` BIT(1) NOT NULL DEFAULT b'0',
    ADD COLUMN `encrypted_totp_secret` VARCHAR(512) DEFAULT NULL,
    ADD COLUMN `last_used_totp_step` BIGINT DEFAULT NULL,
    ADD COLUMN `pending_enrollment_expires_at` DATETIME(6) DEFAULT NULL,
    ADD COLUMN `totp_enrolled_at` DATETIME(6) DEFAULT NULL,
    ADD COLUMN `token_version` BIGINT NOT NULL DEFAULT 0,
    ADD UNIQUE KEY `uk_user_en_email` (`email`),
    ADD UNIQUE KEY `uk_user_en_phone_number` (`phone_number`);

CREATE TABLE IF NOT EXISTS `recovery_codes` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `user_id` BIGINT NOT NULL,
    `code_hash` VARCHAR(128) NOT NULL,
    `used` BIT(1) NOT NULL DEFAULT b'0',
    `created_at` DATETIME(6) NOT NULL,
    `used_at` DATETIME(6) DEFAULT NULL,
    PRIMARY KEY (`id`),
    KEY `idx_recovery_user_used` (`user_id`, `used`),
    KEY `idx_recovery_user_hash` (`user_id`, `code_hash`),
    CONSTRAINT `fk_recovery_codes_user` FOREIGN KEY (`user_id`) REFERENCES `user_en` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- NexusChat fresh database schema bootstrap (MySQL 8.0+)
-- Matches JPA entity mappings with spring.jpa.hibernate.ddl-auto=validate.
--
-- Usage (create the database first, then apply this script to it):
--   CREATE DATABASE IF NOT EXISTS chat_app CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
--   USE chat_app;
--   SOURCE chat-bakend/chat-bakend/sql/init-schema.sql;
--
-- Or from shell:
--   mysql -u <user> -p -e "CREATE DATABASE IF NOT EXISTS chat_app CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
--   mysql -u <user> -p chat_app < chat-bakend/chat-bakend/sql/init-schema.sql
--
-- Notes:
-- - This script uses CREATE TABLE IF NOT EXISTS so it is safe against re-runs
--   and will not overwrite or drop existing tables.
-- - It is intentionally NOT placed in src/main/resources/schema.sql so Spring Boot
--   never executes it automatically against an existing production database.

CREATE TABLE IF NOT EXISTS `user_en` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `account_status` ENUM('ACTIVE', 'PENDING_TOTP') NOT NULL DEFAULT 'ACTIVE',
    `avatar_url` VARCHAR(255) DEFAULT NULL,
    `created_at` DATETIME(6) DEFAULT NULL,
    `deactivated_on` DATETIME(6) DEFAULT NULL,
    `deleted` BIT(1) NOT NULL DEFAULT b'0',
    `deleted_on` DATETIME(6) DEFAULT NULL,
    `email` VARCHAR(255) DEFAULT NULL,
    `encrypted_totp_secret` VARCHAR(512) DEFAULT NULL,
    `is_active` BIT(1) NOT NULL DEFAULT b'1',
    `last_used_totp_step` BIGINT DEFAULT NULL,
    `nick_name` VARCHAR(255) NOT NULL,
    `password` VARCHAR(255) NOT NULL,
    `pending_enrollment_expires_at` DATETIME(6) DEFAULT NULL,
    `phone_number` VARCHAR(20) DEFAULT NULL,
    `phone_verified` BIT(1) NOT NULL DEFAULT b'0',
    `role` ENUM('USER_ROLE') DEFAULT NULL,
    `token_version` BIGINT NOT NULL DEFAULT 0,
    `totp_enabled` BIT(1) NOT NULL DEFAULT b'0',
    `totp_enrolled_at` DATETIME(6) DEFAULT NULL,
    `updated_at` DATETIME(6) DEFAULT NULL,
    `user_id` VARCHAR(255) NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_en_user_id` (`user_id`),
    UNIQUE KEY `uk_user_en_email` (`email`),
    UNIQUE KEY `uk_user_en_phone_number` (`phone_number`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `conversation_en` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `active` BIT(1) NOT NULL,
    `created_at` DATETIME(6) DEFAULT NULL,
    `last_message_at` DATETIME(6) DEFAULT NULL,
    `updated_at` DATETIME(6) DEFAULT NULL,
    `user_one_id` BIGINT NOT NULL,
    `user_two_id` BIGINT NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_conversation_user_pair` (`user_one_id`, `user_two_id`),
    KEY `idx_conversation_updated` (`updated_at` DESC),
    KEY `fk_conversation_user_two` (`user_two_id`),
    CONSTRAINT `fk_conversation_user_one` FOREIGN KEY (`user_one_id`) REFERENCES `user_en` (`id`),
    CONSTRAINT `fk_conversation_user_two` FOREIGN KEY (`user_two_id`) REFERENCES `user_en` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `messages` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `content` TEXT NOT NULL,
    `created_at` DATETIME(6) DEFAULT NULL,
    `deleted_at` DATETIME(6) DEFAULT NULL,
    `edited_at` DATETIME(6) DEFAULT NULL,
    `is_deleted_for_every_one` BIT(1) NOT NULL,
    `is_edited` BIT(1) NOT NULL,
    `original_content` TEXT DEFAULT NULL,
    `sent_at` DATETIME(6) DEFAULT NULL,
    `conversation_id` BIGINT NOT NULL,
    `receiver_id` BIGINT NOT NULL,
    `sender_id` BIGINT NOT NULL,
    PRIMARY KEY (`id`),
    KEY `idx_message_conv_sent_id` (`conversation_id`, `sent_at` DESC, `id` DESC),
    KEY `fk_messages_receiver` (`receiver_id`),
    KEY `fk_messages_sender` (`sender_id`),
    CONSTRAINT `fk_messages_conversation` FOREIGN KEY (`conversation_id`) REFERENCES `conversation_en` (`id`),
    CONSTRAINT `fk_messages_receiver` FOREIGN KEY (`receiver_id`) REFERENCES `user_en` (`id`),
    CONSTRAINT `fk_messages_sender` FOREIGN KEY (`sender_id`) REFERENCES `user_en` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `message_delivery` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `delivered_at` DATETIME(6) DEFAULT NULL,
    `read_at` DATETIME(6) DEFAULT NULL,
    `status` ENUM('BLOCKED', 'DELIVERED', 'READ', 'SENT') DEFAULT NULL,
    `message_id` BIGINT NOT NULL,
    `user_id` BIGINT NOT NULL,
    PRIMARY KEY (`id`),
    KEY `idx_delivery_user_status` (`user_id`, `status`),
    KEY `idx_delivery_msg_user_status` (`message_id`, `user_id`, `status`),
    CONSTRAINT `fk_delivery_message` FOREIGN KEY (`message_id`) REFERENCES `messages` (`id`),
    CONSTRAINT `fk_delivery_user` FOREIGN KEY (`user_id`) REFERENCES `user_en` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `conversation_visibility_en` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `cleared_at` DATETIME(6) DEFAULT NULL,
    `created_at` DATETIME(6) DEFAULT NULL,
    `conversation_id` BIGINT NOT NULL,
    `user_id` BIGINT NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_conversation_user` (`conversation_id`, `user_id`),
    KEY `fk_conv_visibility_user` (`user_id`),
    CONSTRAINT `fk_conv_visibility_conversation` FOREIGN KEY (`conversation_id`) REFERENCES `conversation_en` (`id`),
    CONSTRAINT `fk_conv_visibility_user` FOREIGN KEY (`user_id`) REFERENCES `user_en` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `message_visibility_en` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `deleted_at` DATETIME(6) DEFAULT NULL,
    `message_id` BIGINT NOT NULL,
    `user_id` BIGINT NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_message_user` (`message_id`, `user_id`),
    KEY `fk_msg_visibility_user` (`user_id`),
    CONSTRAINT `fk_msg_visibility_message` FOREIGN KEY (`message_id`) REFERENCES `messages` (`id`),
    CONSTRAINT `fk_msg_visibility_user` FOREIGN KEY (`user_id`) REFERENCES `user_en` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `message_reaction_en` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `created_at` DATETIME(6) NOT NULL,
    `emoji` VARCHAR(32) NOT NULL,
    `updated_at` DATETIME(6) DEFAULT NULL,
    `message_id` BIGINT NOT NULL,
    `user_id` BIGINT NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_message_reaction_user` (`message_id`, `user_id`),
    KEY `idx_reaction_user` (`user_id`),
    CONSTRAINT `fk_reaction_message` FOREIGN KEY (`message_id`) REFERENCES `messages` (`id`),
    CONSTRAINT `fk_reaction_user` FOREIGN KEY (`user_id`) REFERENCES `user_en` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `online_presence_en` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `last_seen_at` DATETIME(6) DEFAULT NULL,
    `user_id` BIGINT NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_online_presence_user` (`user_id`),
    CONSTRAINT `fk_online_presence_user` FOREIGN KEY (`user_id`) REFERENCES `user_en` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `user_blocks` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `blocked_at` DATETIME(6) DEFAULT NULL,
    `blocked_id` BIGINT NOT NULL,
    `blocker_id` BIGINT NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_blocker_blocked` (`blocker_id`, `blocked_id`),
    KEY `idx_blocked` (`blocked_id`),
    CONSTRAINT `fk_user_blocks_blocked` FOREIGN KEY (`blocked_id`) REFERENCES `user_en` (`id`),
    CONSTRAINT `fk_user_blocks_blocker` FOREIGN KEY (`blocker_id`) REFERENCES `user_en` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `media_en` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `content_type` VARCHAR(255) NOT NULL,
    `created_at` DATETIME(6) DEFAULT NULL,
    `file_size` BIGINT NOT NULL,
    `media_type` ENUM('AUDIO', 'DOCUMENT', 'IMAGE', 'VIDEO') NOT NULL,
    `original_file_name` VARCHAR(255) NOT NULL,
    `storage_key` VARCHAR(255) NOT NULL,
    `uploaded_by` BIGINT NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_media_en_storage_key` (`storage_key`),
    KEY `fk_media_uploaded_by` (`uploaded_by`),
    CONSTRAINT `fk_media_uploaded_by` FOREIGN KEY (`uploaded_by`) REFERENCES `user_en` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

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

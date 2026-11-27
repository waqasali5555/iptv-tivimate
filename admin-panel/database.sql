-- ============================================================================
-- Plexo White-Label IPTV Admin Panel — MySQL 8+ / MariaDB Schema
-- ============================================================================

CREATE DATABASE IF NOT EXISTS `plexo_admin`
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE `plexo_admin`;

-- ----------------------------------------------------------------------------
-- 1. Admin Users (Default login: admin / admin123 — change after first login!)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `admins` (
  `id` INT UNSIGNED NOT NULL AUTO_INCREMENT,
  `username` VARCHAR(64) NOT NULL,
  `password_hash` VARCHAR(255) NOT NULL,
  `created_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uniq_admin_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO `admins` (`username`, `password_hash`)
VALUES ('admin', '$2y$12$V28meFao9Uhn4Y6f4UQsguPqiDs9o20P.4wEZJ/KyVARVk/aM1eUW')
ON DUPLICATE KEY UPDATE `username` = VALUES(`username`);

-- ----------------------------------------------------------------------------
-- 2. Prioritized Failover DNS Servers (4+ Active Servers Supported)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `dns_servers` (
  `id` INT UNSIGNED NOT NULL AUTO_INCREMENT,
  `label` VARCHAR(100) NOT NULL DEFAULT 'Portal DNS',
  `dns_url` VARCHAR(255) NOT NULL,
  `priority` INT NOT NULL DEFAULT 1,
  `is_active` TINYINT(1) NOT NULL DEFAULT 1,
  `created_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_dns_priority_active` (`is_active`, `priority`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO `dns_servers` (`id`, `label`, `dns_url`, `priority`, `is_active`) VALUES
  (1, 'Primary Portal DNS 1', 'https://dns1.plextech-iptv.example.com', 1, 1),
  (2, 'Failover DNS 2 (CDN)', 'https://dns2.plextech-iptv.example.com', 2, 1),
  (3, 'Failover DNS 3 (EU)',  'https://dns3.plextech-iptv.example.com', 3, 1),
  (4, 'Failover DNS 4 (ISP Bypass)', 'https://dns4.plextech-iptv.example.com', 4, 1)
ON DUPLICATE KEY UPDATE `label` = VALUES(`label`);

-- ----------------------------------------------------------------------------
-- 3. Registered TV / Firestick / Mobile Devices (MAC + 6-Digit Key)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `devices` (
  `id` INT UNSIGNED NOT NULL AUTO_INCREMENT,
  `mac_address` VARCHAR(32) NOT NULL,
  `device_key` VARCHAR(16) NOT NULL,
  `customer_note` VARCHAR(255) NOT NULL DEFAULT '',
  `status` ENUM('active', 'expired', 'blocked', 'pending') NOT NULL DEFAULT 'pending',
  `expiry_date` DATE NULL DEFAULT NULL,
  `last_seen_at` TIMESTAMP NULL DEFAULT NULL,
  `created_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uniq_device_mac` (`mac_address`),
  KEY `idx_device_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 4. Assigned IPTV Playlists per Device MAC (Slots 1..3+)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `device_playlists` (
  `id` INT UNSIGNED NOT NULL AUTO_INCREMENT,
  `device_id` INT UNSIGNED NOT NULL,
  `slot_number` TINYINT UNSIGNED NOT NULL,
  `playlist_name` VARCHAR(100) NOT NULL,
  `playlist_type` ENUM('xtream', 'm3u') NOT NULL DEFAULT 'xtream',
  `dns_url` VARCHAR(255) NOT NULL DEFAULT '',
  `username` VARCHAR(128) NOT NULL DEFAULT '',
  `password` VARCHAR(128) NOT NULL DEFAULT '',
  `m3u_url` TEXT NULL,
  `updated_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uniq_device_slot` (`device_id`, `slot_number`),
  CONSTRAINT `fk_playlists_device`
    FOREIGN KEY (`device_id`) REFERENCES `devices` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE DATABASE IF NOT EXISTS url_shortener
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE url_shortener;

CREATE TABLE IF NOT EXISTS users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    email VARCHAR(120) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    role VARCHAR(20) NOT NULL DEFAULT 'USER',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS short_urls (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    short_code VARCHAR(64) NOT NULL UNIQUE,
    original_url VARCHAR(2048) NOT NULL,
    title VARCHAR(150) NULL,
    custom_alias BOOLEAN NOT NULL DEFAULT FALSE,
    password_hash VARCHAR(100) NULL,
    expires_at DATETIME NULL,
    click_count BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    user_id BIGINT NOT NULL,
    CONSTRAINT fk_short_urls_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    INDEX idx_short_urls_code (short_code),
    INDEX idx_short_urls_user (user_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS click_events (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    short_url_id BIGINT NOT NULL,
    clicked_at DATETIME NOT NULL,
    ip_address VARCHAR(64) NULL,
    country VARCHAR(100) NOT NULL DEFAULT 'Unknown',
    device_type VARCHAR(50) NOT NULL DEFAULT 'Unknown',
    browser VARCHAR(80) NOT NULL DEFAULT 'Unknown',
    os VARCHAR(80) NOT NULL DEFAULT 'Unknown',
    user_agent VARCHAR(512) NULL,
    referer VARCHAR(512) NULL,
    CONSTRAINT fk_click_events_short_url FOREIGN KEY (short_url_id) REFERENCES short_urls (id) ON DELETE CASCADE,
    INDEX idx_click_events_url_date (short_url_id, clicked_at)
) ENGINE=InnoDB;

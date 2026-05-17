-- MatchMate Database Schema
-- MySQL 8.x compatible

CREATE DATABASE IF NOT EXISTS matchmate_db;
USE matchmate_db;

-- ========================================
-- Users table
-- ========================================
CREATE TABLE users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(255) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    role ENUM('USER', 'ADMIN') NOT NULL DEFAULT 'USER',
    status ENUM('ACTIVE', 'BANNED', 'DEACTIVATED') NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_users_email (email),
    INDEX idx_users_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ========================================
-- Profiles table
-- ========================================
CREATE TABLE profiles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE,
    name VARCHAR(255) NOT NULL,
    age INT,
    gender ENUM('MALE', 'FEMALE', 'OTHER'),
    profession VARCHAR(255),
    education VARCHAR(255),
    location VARCHAR(255),
    bio VARCHAR(1000),
    interests VARCHAR(255),
    CONSTRAINT fk_profiles_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_profiles_location (location),
    INDEX idx_profiles_gender (gender)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ========================================
-- Preferences table
-- ========================================
CREATE TABLE preferences (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE,
    preferred_age_min INT,
    preferred_age_max INT,
    preferred_location VARCHAR(255),
    preferred_education VARCHAR(255),
    preferred_profession VARCHAR(255),
    CONSTRAINT fk_preferences_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ========================================
-- Interactions table
-- ========================================
CREATE TABLE interactions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    sender_id BIGINT NOT NULL,
    receiver_id BIGINT NOT NULL,
    interaction_type ENUM('LIKE', 'PASS') NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_interactions_sender FOREIGN KEY (sender_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_interactions_receiver FOREIGN KEY (receiver_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT uq_sender_receiver UNIQUE (sender_id, receiver_id),
    INDEX idx_interactions_sender (sender_id),
    INDEX idx_interactions_type (interaction_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

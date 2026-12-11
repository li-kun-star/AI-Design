-- V1__init_schema.sql
-- AI-Design Platform Core Schema (MySQL 8.0, utf8mb4_unicode_ci)

CREATE TABLE users (
    id BIGINT NOT NULL AUTO_INCREMENT,
    username VARCHAR(32) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    nickname VARCHAR(32) NOT NULL,
    avatar_url VARCHAR(255) NULL,
    credits INT NOT NULL DEFAULT 20,
    status ENUM('ACTIVE', 'DISABLED') NOT NULL DEFAULT 'ACTIVE',
    last_active_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    CONSTRAINT uk_users_username UNIQUE (username),
    CONSTRAINT chk_users_credits CHECK (credits >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE user_daily_activity (
    active_date DATE NOT NULL,
    user_id BIGINT NOT NULL,
    PRIMARY KEY (active_date, user_id),
    CONSTRAINT fk_uda_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE admins (
    id BIGINT NOT NULL AUTO_INCREMENT,
    username VARCHAR(32) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    status ENUM('ACTIVE', 'DISABLED') NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    CONSTRAINT uk_admins_username UNIQUE (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE style_templates (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(64) NOT NULL,
    cover_image_url VARCHAR(255) NOT NULL,
    style_prompt VARCHAR(500) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    status ENUM('ENABLED', 'DISABLED') NOT NULL DEFAULT 'ENABLED',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    CONSTRAINT uk_style_templates_name UNIQUE (name),
    INDEX idx_style_status_sort (status, sort_order, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE works (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    work_type ENUM('STYLE_IMAGE', 'WHITEBOARD_IMAGE', 'CREATIVE_TEXT') NOT NULL,
    title VARCHAR(100) NOT NULL,
    image_url VARCHAR(255) NULL,
    text_content TEXT NULL,
    source_image_url VARCHAR(255) NULL,
    style_template_id BIGINT NULL,
    text_category ENUM('STORY', 'COPYWRITING') NULL,
    keywords VARCHAR(100) NULL,
    review_status ENUM('PRIVATE', 'PENDING', 'APPROVED', 'REJECTED') NOT NULL DEFAULT 'PRIVATE',
    reject_reason VARCHAR(200) NULL,
    like_count INT NOT NULL DEFAULT 0,
    comment_count INT NOT NULL DEFAULT 0,
    published_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    CONSTRAINT fk_works_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_works_style FOREIGN KEY (style_template_id) REFERENCES style_templates (id),
    CONSTRAINT chk_works_like_count CHECK (like_count >= 0),
    CONSTRAINT chk_works_comment_count CHECK (comment_count >= 0),
    INDEX idx_works_user_created (user_id, created_at DESC),
    INDEX idx_works_gallery_time (review_status, work_type, published_at DESC),
    INDEX idx_works_gallery_likes (review_status, work_type, like_count DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE work_likes (
    id BIGINT NOT NULL AUTO_INCREMENT,
    work_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    CONSTRAINT uk_work_like UNIQUE (work_id, user_id),
    CONSTRAINT fk_work_likes_work FOREIGN KEY (work_id) REFERENCES works (id),
    CONSTRAINT fk_work_likes_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE work_comments (
    id BIGINT NOT NULL AUTO_INCREMENT,
    work_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    content VARCHAR(300) NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    CONSTRAINT fk_work_comments_work FOREIGN KEY (work_id) REFERENCES works (id),
    CONSTRAINT fk_work_comments_user FOREIGN KEY (user_id) REFERENCES users (id),
    INDEX idx_comment_work_created (work_id, created_at ASC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE whiteboard_rooms (
    id BIGINT NOT NULL AUTO_INCREMENT,
    room_code VARCHAR(12) NOT NULL,
    creator_user_id BIGINT NOT NULL,
    max_participants TINYINT NOT NULL DEFAULT 6,
    status ENUM('ACTIVE', 'CLOSED') NOT NULL DEFAULT 'ACTIVE',
    last_activity_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    closed_at DATETIME(3) NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_whiteboard_room_code UNIQUE (room_code),
    CONSTRAINT fk_whiteboard_creator FOREIGN KEY (creator_user_id) REFERENCES users (id),
    CONSTRAINT chk_whiteboard_max_participants CHECK (max_participants BETWEEN 2 AND 6)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE recharge_packages (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(64) NOT NULL,
    price_cents INT NOT NULL,
    credits INT NOT NULL,
    status ENUM('ENABLED', 'DISABLED') NOT NULL DEFAULT 'ENABLED',
    sort_order INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT chk_package_price CHECK (price_cents > 0),
    CONSTRAINT chk_package_credits CHECK (credits > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE recharge_orders (
    id BIGINT NOT NULL AUTO_INCREMENT,
    order_no VARCHAR(40) NOT NULL,
    user_id BIGINT NOT NULL,
    package_id BIGINT NOT NULL,
    package_name VARCHAR(64) NOT NULL,
    amount_cents INT NOT NULL,
    credits INT NOT NULL,
    status ENUM('PENDING', 'PAID', 'CANCELLED') NOT NULL DEFAULT 'PENDING',
    trade_no VARCHAR(64) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    paid_at DATETIME(3) NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_orders_order_no UNIQUE (order_no),
    CONSTRAINT uk_orders_trade_no UNIQUE (trade_no),
    CONSTRAINT fk_orders_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_orders_package FOREIGN KEY (package_id) REFERENCES recharge_packages (id),
    CONSTRAINT chk_orders_amount CHECK (amount_cents > 0),
    CONSTRAINT chk_orders_credits CHECK (credits > 0),
    INDEX idx_orders_user_created (user_id, created_at DESC),
    INDEX idx_orders_status_created (status, created_at DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE ai_call_logs (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    capability ENUM('STYLE_TRANSFER', 'TEXT_CREATIVE', 'DESIGN_ADVICE') NOT NULL,
    status ENUM('SUCCESS', 'FAILED') NOT NULL,
    duration_ms INT NOT NULL,
    error_summary VARCHAR(255) NULL,
    credits_charged INT NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    CONSTRAINT fk_aicall_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT chk_aicall_duration CHECK (duration_ms >= 0),
    INDEX idx_aicall_created_cap_status (created_at, capability, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- V3__agent_collab_workspace.sql
-- Unified AI Creative Workspace, Multimodal ReAct Agent, Real-Time Group Collaboration & Token Billing

CREATE TABLE creative_sessions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    owner_user_id BIGINT NOT NULL,
    title VARCHAR(100) NOT NULL DEFAULT '未命名创意会话',
    preset ENUM('GENERAL', 'IMAGE', 'COPYWRITING') NOT NULL DEFAULT 'GENERAL',
    collab_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    room_code VARCHAR(12) NULL,
    max_participants TINYINT NOT NULL DEFAULT 6,
    collab_status ENUM('SOLO', 'ACTIVE', 'CLOSED') NOT NULL DEFAULT 'SOLO',
    whiteboard_bg_url VARCHAR(255) NULL,
    next_artifact_version INT NOT NULL DEFAULT 1,
    last_activity_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    CONSTRAINT uk_session_room_code UNIQUE (room_code),
    CONSTRAINT fk_session_owner FOREIGN KEY (owner_user_id) REFERENCES users (id),
    CONSTRAINT chk_session_max_participants CHECK (max_participants BETWEEN 2 AND 6),
    CONSTRAINT chk_session_next_artifact_ver CHECK (next_artifact_version >= 1),
    INDEX idx_session_owner_activity (owner_user_id, last_activity_at DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE session_attachments (
    id BIGINT NOT NULL AUTO_INCREMENT,
    session_id BIGINT NOT NULL,
    attachment_key VARCHAR(32) NOT NULL,
    source_type ENUM('UPLOAD', 'WHITEBOARD_SNAPSHOT', 'ARTIFACT_REF') NOT NULL,
    file_url VARCHAR(255) NOT NULL,
    mime_type VARCHAR(32) NOT NULL,
    uploaded_by_user_id BIGINT NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    CONSTRAINT uk_session_attachment_key UNIQUE (session_id, attachment_key),
    CONSTRAINT fk_attachment_session FOREIGN KEY (session_id) REFERENCES creative_sessions (id) ON DELETE CASCADE,
    CONSTRAINT fk_attachment_user FOREIGN KEY (uploaded_by_user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE session_messages (
    id BIGINT NOT NULL AUTO_INCREMENT,
    session_id BIGINT NOT NULL,
    sender_type ENUM('USER', 'ASSISTANT', 'SYSTEM') NOT NULL,
    sender_user_id BIGINT NULL,
    content TEXT NOT NULL,
    mention_ai BOOLEAN NOT NULL DEFAULT FALSE,
    attachments_json TEXT NULL,
    tool_steps_json TEXT NULL,
    prompt_tokens INT NOT NULL DEFAULT 0,
    completion_tokens INT NOT NULL DEFAULT 0,
    total_tokens INT NOT NULL DEFAULT 0,
    credits_charged INT NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    CONSTRAINT fk_message_session FOREIGN KEY (session_id) REFERENCES creative_sessions (id) ON DELETE CASCADE,
    CONSTRAINT fk_message_user FOREIGN KEY (sender_user_id) REFERENCES users (id),
    CONSTRAINT chk_msg_prompt_tokens CHECK (prompt_tokens >= 0),
    CONSTRAINT chk_msg_completion_tokens CHECK (completion_tokens >= 0),
    CONSTRAINT chk_msg_total_tokens CHECK (total_tokens >= 0),
    CONSTRAINT chk_msg_credits_charged CHECK (credits_charged >= 0),
    INDEX idx_session_msg_order (session_id, id ASC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE session_artifacts (
    id BIGINT NOT NULL AUTO_INCREMENT,
    session_id BIGINT NOT NULL,
    version_no INT NOT NULL,
    artifact_type ENUM('IMAGE', 'TEXT') NOT NULL,
    title VARCHAR(100) NOT NULL,
    image_url VARCHAR(255) NULL,
    source_image_url VARCHAR(255) NULL,
    style_template_id BIGINT NULL,
    text_category ENUM('STORY', 'COPYWRITING') NULL,
    text_content TEXT NULL,
    keywords VARCHAR(100) NULL,
    created_by_user_id BIGINT NOT NULL,
    source_message_id BIGINT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    CONSTRAINT uk_session_artifact_version UNIQUE (session_id, version_no),
    CONSTRAINT fk_artifact_session FOREIGN KEY (session_id) REFERENCES creative_sessions (id) ON DELETE CASCADE,
    CONSTRAINT fk_artifact_style FOREIGN KEY (style_template_id) REFERENCES style_templates (id),
    CONSTRAINT fk_artifact_user FOREIGN KEY (created_by_user_id) REFERENCES users (id),
    CONSTRAINT fk_artifact_message FOREIGN KEY (source_message_id) REFERENCES session_messages (id) ON DELETE SET NULL,
    CONSTRAINT chk_artifact_version_no CHECK (version_no >= 1),
    INDEX idx_session_artifact_type (session_id, artifact_type, version_no DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE ai_call_logs
    MODIFY COLUMN capability ENUM('STYLE_TRANSFER', 'TEXT_CREATIVE', 'DESIGN_ADVICE', 'AGENT_CHAT', 'IMAGE_GENERATION', 'COPYWRITING_DRAFT') NOT NULL,
    ADD COLUMN session_id BIGINT NULL AFTER user_id,
    ADD COLUMN prompt_tokens INT NOT NULL DEFAULT 0 AFTER credits_charged,
    ADD COLUMN completion_tokens INT NOT NULL DEFAULT 0 AFTER prompt_tokens,
    ADD COLUMN total_tokens INT NOT NULL DEFAULT 0 AFTER completion_tokens,
    ADD CONSTRAINT fk_aicall_session FOREIGN KEY (session_id) REFERENCES creative_sessions (id) ON DELETE SET NULL,
    ADD CONSTRAINT chk_aicall_prompt_tokens CHECK (prompt_tokens >= 0),
    ADD CONSTRAINT chk_aicall_completion_tokens CHECK (completion_tokens >= 0),
    ADD CONSTRAINT chk_aicall_total_tokens CHECK (total_tokens >= 0);

DROP TABLE IF EXISTS whiteboard_rooms;

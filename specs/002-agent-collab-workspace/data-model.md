# Data Model: 统一 AI 创意共创工作台、多轮智能体与灵感画廊

**Feature**: `002-agent-collab-workspace` | **Database**: MySQL 8.0 (`utf8mb4_unicode_ci`) | **Date**: 2026-12-14

All schema changes are delivered via Flyway migration `V3__agent_collab_workspace.sql` on top of existing `V1__init_schema.sql` and `V2__seed_defaults.sql`. Every table, column, enum, and constraint traces directly to [spec.md](./spec.md) and complies with [constitution.md](../../.specify/memory/constitution.md) (no speculative bucket fields such as `ext`, `metadata`, or `reserved`).

## Entity Relationship Overview

```text
users (1) ──< (N) creative_sessions
creative_sessions (1) ──< (N) session_attachments >── (1) users
creative_sessions (1) ──< (N) session_messages >── (0..1) users
creative_sessions (1) ──< (N) session_artifacts >── (1) users
session_artifacts (N) >── (0..1) style_templates
session_artifacts (N) >── (0..1) session_messages

users (1) ──< (N) works >── (0..1) style_templates
works (1) ──< (N) work_likes >── (1) users
works (1) ──< (N) work_comments >── (1) users

users (1) ──< (N) user_daily_activity
users (1) ──< (N) recharge_orders >── (1) recharge_packages
users (1) ──< (N) ai_call_logs >── (0..1) creative_sessions
admins (standalone operator table)
```

---

## New & Evolved Tables (`V3__agent_collab_workspace.sql`)

### 1. `creative_sessions` (创意会话 / 协作房间) — **NEW**

| Column | Type | Nullable | Default | Constraints / Validation | Spec Trace |
|--------|------|----------|---------|--------------------------|------------|
| `id` | `BIGINT` | NO | `AUTO_INCREMENT` | `PRIMARY KEY` | FR-004 |
| `owner_user_id` | `BIGINT` | NO | — | `FK -> users(id)` | FR-004, FR-015 |
| `title` | `VARCHAR(100)` | NO | `'未命名创意会话'` | Trimmed length 1–100 chars | FR-004 |
| `preset` | `ENUM('GENERAL','IMAGE','COPYWRITING')` | NO | `'GENERAL'` | Agent system prompt preset | FR-005 |
| `collab_enabled` | `BOOLEAN` | NO | `FALSE` | `TRUE` when in group-chat collaboration mode | FR-011, FR-012 |
| `room_code` | `VARCHAR(12)` | YES | `NULL` | `UNIQUE`, 8-char uppercase alphanumeric generated when collab enabled | FR-011 |
| `max_participants` | `TINYINT` | NO | `6` | `CHECK (max_participants BETWEEN 2 AND 6)` | FR-011 |
| `collab_status` | `ENUM('SOLO','ACTIVE','CLOSED')` | NO | `'SOLO'` | Collaboration lifecycle state | FR-011, FR-015 |
| `whiteboard_bg_url` | `VARCHAR(255)` | YES | `NULL` | Active whiteboard background image URL | FR-017 |
| `next_artifact_version` | `INT` | NO | `1` | Monotonic counter for `v1, v2...` (`CHECK >= 1`) | FR-020 |
| `last_activity_at` | `DATETIME(3)` | NO | `CURRENT_TIMESTAMP(3)` | Updated on message, artifact, or whiteboard activity | Key Entity |
| `created_at` | `DATETIME(3)` | NO | `CURRENT_TIMESTAMP(3)` | Immutable | Key Entity |
| `updated_at` | `DATETIME(3)` | NO | `CURRENT_TIMESTAMP(3)` | `ON UPDATE CURRENT_TIMESTAMP(3)` | — |

*Indexes*:
- `uk_session_room_code (room_code)`
- `idx_session_owner_activity (owner_user_id, last_activity_at DESC)`

*State Transitions (`collab_status` & `collab_enabled`)*:
- Initial: `collab_status = 'SOLO'`, `collab_enabled = FALSE`, `room_code = NULL`
- Owner enables collaboration (`SOLO` or `CLOSED` → `ACTIVE`): sets `collab_enabled = TRUE`, `collab_status = 'ACTIVE'`, generates unique 8-char `room_code` (if absent) and sets `max_participants` (`2..6`).
- Owner closes collaboration (`ACTIVE` → `CLOSED`): sets `collab_enabled = FALSE`, `collab_status = 'CLOSED'`; disconnects non-owner participants with `COLLAB_CLOSED`; owner retains full read/write solo access to all messages and artifacts.

---

### 2. `session_attachments` (会话多模态附件与白板快照) — **NEW**

| Column | Type | Nullable | Default | Constraints / Validation | Spec Trace |
|--------|------|----------|---------|--------------------------|------------|
| `id` | `BIGINT` | NO | `AUTO_INCREMENT` | `PRIMARY KEY` | FR-006, FR-018 |
| `session_id` | `BIGINT` | NO | — | `FK -> creative_sessions(id) ON DELETE CASCADE` | FR-006 |
| `attachment_key` | `VARCHAR(32)` | NO | — | Unique within session (e.g. `img_1`, `wb_2`, `art_v1`) | FR-007, FR-008 |
| `source_type` | `ENUM('UPLOAD','WHITEBOARD_SNAPSHOT','ARTIFACT_REF')` | NO | — | Origin of image attachment | FR-006, FR-018, FR-021 |
| `file_url` | `VARCHAR(255)` | NO | — | Stored image URL under `/api/files/...` | FR-006 |
| `mime_type` | `VARCHAR(32)` | NO | — | Allowed: `image/jpeg`, `image/png`, `image/webp` | FR-006 |
| `uploaded_by_user_id` | `BIGINT` | NO | — | `FK -> users(id)` | Key Entity |
| `created_at` | `DATETIME(3)` | NO | `CURRENT_TIMESTAMP(3)` | Immutable | — |

*Indexes*:
- `uk_session_attachment_key (session_id, attachment_key)`

---

### 3. `session_messages` (会话对话与群聊消息) — **NEW**

| Column | Type | Nullable | Default | Constraints / Validation | Spec Trace |
|--------|------|----------|---------|--------------------------|------------|
| `id` | `BIGINT` | NO | `AUTO_INCREMENT` | `PRIMARY KEY` | FR-004 |
| `session_id` | `BIGINT` | NO | — | `FK -> creative_sessions(id) ON DELETE CASCADE` | FR-004 |
| `sender_type` | `ENUM('USER','ASSISTANT','SYSTEM')` | NO | — | Message author role | Key Entity |
| `sender_user_id` | `BIGINT` | YES | `NULL` | `FK -> users(id)`; required when `sender_type == 'USER'` | FR-012, FR-013 |
| `content` | `TEXT` | NO | — | Message text (user input max 2,000 chars) | FR-004, FR-012 |
| `mention_ai` | `BOOLEAN` | NO | `FALSE` | `TRUE` when explicitly triggering Agent | FR-012 |
| `attachments_json` | `JSON` | YES | `NULL` | Structured array of `{attachmentKey, sourceType, fileUrl}` | FR-006, FR-018 |
| `tool_steps_json` | `JSON` | YES | `NULL` | Structured array of `{stepIndex, toolName, status, summary, durationMs, artifactVersion}` for collapsible UI card | FR-009 |
| `prompt_tokens` | `INT` | NO | `0` | `CHECK (prompt_tokens >= 0)` | FR-027, FR-029 |
| `completion_tokens` | `INT` | NO | `0` | `CHECK (completion_tokens >= 0)` | FR-027, FR-029 |
| `total_tokens` | `INT` | NO | `0` | `CHECK (total_tokens >= 0)` | FR-027, FR-029 |
| `credits_charged` | `INT` | NO | `0` | Total credits charged for this turn (`CHECK >= 0`) | FR-027 |
| `created_at` | `DATETIME(3)` | NO | `CURRENT_TIMESTAMP(3)` | Immutable | Key Entity |

*Indexes*:
- `idx_session_msg_order (session_id, id ASC)`

---

### 4. `session_artifacts` (右侧成品与历史版本) — **NEW**

| Column | Type | Nullable | Default | Constraints / Validation | Spec Trace |
|--------|------|----------|---------|--------------------------|------------|
| `id` | `BIGINT` | NO | `AUTO_INCREMENT` | `PRIMARY KEY` | FR-020 |
| `session_id` | `BIGINT` | NO | — | `FK -> creative_sessions(id) ON DELETE CASCADE` | FR-020 |
| `version_no` | `INT` | NO | — | Monotonic per session (`1, 2, 3...`), `CHECK (version_no >= 1)` | FR-020 |
| `artifact_type` | `ENUM('IMAGE','TEXT')` | NO | — | Deliverable discriminator | FR-020 |
| `title` | `VARCHAR(100)` | NO | — | Length 1–100 chars | FR-020, FR-023 |
| `image_url` | `VARCHAR(255)` | YES | `NULL` | Required when `artifact_type == 'IMAGE'` | FR-021 |
| `source_image_url` | `VARCHAR(255)` | YES | `NULL` | Optional reference/whiteboard image URL for before/after compare | FR-021 |
| `style_template_id` | `BIGINT` | YES | `NULL` | `FK -> style_templates(id)` | FR-008 |
| `text_category` | `ENUM('STORY','COPYWRITING')` | YES | `NULL` | Required when `artifact_type == 'TEXT'` | FR-008, FR-022 |
| `text_content` | `TEXT` | YES | `NULL` | Required when `artifact_type == 'TEXT'` (max 5,000 chars) | FR-022 |
| `keywords` | `VARCHAR(100)` | YES | `NULL` | Optional comma-joined keywords for `TEXT` artifacts | FR-008 |
| `created_by_user_id` | `BIGINT` | NO | — | `FK -> users(id)` (user who triggered the Agent turn) | Key Entity |
| `source_message_id` | `BIGINT` | YES | `NULL` | `FK -> session_messages(id) ON DELETE SET NULL` | Key Entity |
| `created_at` | `DATETIME(3)` | NO | `CURRENT_TIMESTAMP(3)` | Immutable | FR-020 |
| `updated_at` | `DATETIME(3)` | NO | `CURRENT_TIMESTAMP(3)` | Updated when creator tweaks text artifact | FR-022 |

*Indexes*:
- `uk_session_artifact_version (session_id, version_no)`
- `idx_session_artifact_type (session_id, artifact_type, version_no DESC)`

---

### 5. `ai_call_logs` (AI 调用监控记录) — **EVOLVED**

*Existing columns preserved*, updated in `V3__agent_collab_workspace.sql`:

| Change | Column | Type | Nullable | Default | Constraints / Validation | Spec Trace |
|--------|--------|------|----------|---------|--------------------------|------------|
| Modify | `capability` | `ENUM('STYLE_TRANSFER','TEXT_CREATIVE','DESIGN_ADVICE','AGENT_CHAT','IMAGE_GENERATION','COPYWRITING_DRAFT')` | NO | — | Retains historical enum values + adds v2.0 Agent capabilities | FR-029 |
| Add | `session_id` | `BIGINT` | YES | `NULL` | `FK -> creative_sessions(id) ON DELETE SET NULL` | FR-029 |
| Add | `prompt_tokens` | `INT` | NO | `0` | `CHECK (prompt_tokens >= 0)` | FR-027, FR-029 |
| Add | `completion_tokens` | `INT` | NO | `0` | `CHECK (completion_tokens >= 0)` | FR-027, FR-029 |
| Add | `total_tokens` | `INT` | NO | `0` | `CHECK (total_tokens >= 0)` | FR-027, FR-029 |

*Indexes*:
- Existing `idx_aicall_created_cap_status (created_at, capability, status)` preserved.

---

### 6. Deprecated & Preserved Existing Tables

- **Dropped in `V3`**: `whiteboard_rooms` (replaced by `creative_sessions` after removing standalone whiteboard controller/handler).
- **Preserved unchanged** (reused directly by Auth, Gallery, My Works, Recharge, Admin):
  - `users` (`credits INT NOT NULL DEFAULT 20 CHECK (credits >= 0)`, `status ENUM('ACTIVE','DISABLED')`)
  - `user_daily_activity`
  - `admins`
  - `style_templates`
  - `works` (`work_type ENUM('STYLE_IMAGE','WHITEBOARD_IMAGE','CREATIVE_TEXT')`, `source_image_url` already nullable for text-to-image works saved from `IMAGE` artifacts; `review_status ENUM('PRIVATE','PENDING','APPROVED','REJECTED')`)
  - `work_likes` (`uk_work_like (work_id, user_id)`)
  - `work_comments` (`content VARCHAR(300)`)
  - `recharge_packages`
  - `recharge_orders` (idempotent `PENDING -> PAID` update)

---

## In-Memory Runtime State (`SessionRuntimeState`, non-persisted)

Managed per active `sessionId` by `SessionRuntimeRegistry`:

- `sessionId: Long`
- `activeConnections: Map<String, ParticipantConnection>` — tracks open WebSocket sessions (`wsSessionId -> {userId, nickname, wsSession}`); enforces distinct online user limit `<= maxParticipants` (`2..6`) when `collabEnabled == true`.
- `whiteboardSeq: AtomicLong` + `strokes: List<StrokeRecord>` — ordered in-memory canvas stroke sequence (supporting atomic append, undo-last-stroke, clear); `whiteboardBgUrl` mirrored from DB for instant `SESSION_STATE_SYNC`.
- `agentRunning: boolean` + `pendingQueue: ArrayDeque<AgentRunTask>` — strictly bounded to `MAX_PENDING_QUEUE_SIZE = 3` (`FR-014`); FIFO serial execution via single-worker handoff per session so multi-turn context stays strictly ordered while group chat & whiteboard frames remain non-blocking.

---

## Artifact → Work Save Mapping (`FR-023`)

When any authorized user clicks **"保存到我的作品"** on a `SessionArtifact`:
- If `artifact_type == 'IMAGE'`: inserts `Work` with `userId = requestingUser.id`, `workType = WorkType.STYLE_IMAGE`, `title = validatedTitle`, `imageUrl = artifact.imageUrl`, `sourceImageUrl = artifact.sourceImageUrl`, `styleTemplateId = artifact.styleTemplateId`, `reviewStatus = ReviewStatus.PRIVATE`.
- If `artifact_type == 'TEXT'`: inserts `Work` with `userId = requestingUser.id`, `workType = WorkType.CREATIVE_TEXT`, `title = validatedTitle`, `textCategory = artifact.textCategory`, `textContent = artifact.textContent`, `keywords = artifact.keywords`, `reviewStatus = ReviewStatus.PRIVATE`.
- Whiteboard direct snapshot (`FR-019`): inserts `Work` with `userId = requestingUser.id`, `workType = WorkType.WHITEBOARD_IMAGE`, `title = validatedTitle`, `imageUrl = storedUrl`, `reviewStatus = ReviewStatus.PRIVATE`.

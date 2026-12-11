# Data Model: AI-Design 智能创意设计与实时协作平台

**Feature**: `001-ai-creative-platform` | **Database**: MySQL 8.0 (`utf8mb4_unicode_ci`) | **Date**: 2026-12-11

All tables, columns, enums, and constraints trace directly to [spec.md](./spec.md) and adhere to `.specify/memory/constitution.md` (no speculative extension columns such as `ext`, `metadata`, or `reserved`).

## Entity Relationship Overview

```text
users (1) ──< (N) user_daily_activity
users (1) ──< (N) works >── (0..1) style_templates
works (1) ──< (N) work_likes >── (1) users
works (1) ──< (N) work_comments >── (1) users
users (1) ──< (N) whiteboard_rooms
users (1) ──< (N) recharge_orders >── (1) recharge_packages
users (1) ──< (N) ai_call_logs
admins (standalone operator table)
```

---

## Tables & Constraints

### 1. `users` (创作者用户)

| Column | Type | Nullable | Default | Constraints / Validation | Spec Trace |
|--------|------|----------|---------|--------------------------|------------|
| `id` | `BIGINT` | NO | `AUTO_INCREMENT` | `PRIMARY KEY` | Key Entity: User |
| `username` | `VARCHAR(32)` | NO | — | `UNIQUE`, length 3–32 chars, `[a-zA-Z0-9_]+` | FR-001 |
| `password_hash` | `VARCHAR(100)` | NO | — | BCrypt hash (raw input 6–32 chars) | FR-001 |
| `nickname` | `VARCHAR(32)` | NO | — | Length 1–32 chars | Key Entity: User |
| `avatar_url` | `VARCHAR(255)` | YES | `NULL` | Valid relative file path or URL | Key Entity: User |
| `credits` | `INT` | NO | `20` | `CHECK (credits >= 0)` | FR-001, FR-020 |
| `status` | `ENUM('ACTIVE','DISABLED')` | NO | `'ACTIVE'` | Account access state | FR-003 |
| `last_active_at` | `DATETIME(3)` | YES | `NULL` | Updated on authenticated activity | Key Entity: User |
| `created_at` | `DATETIME(3)` | NO | `CURRENT_TIMESTAMP(3)` | Immutable | Key Entity: User |
| `updated_at` | `DATETIME(3)` | NO | `CURRENT_TIMESTAMP(3)` | `ON UPDATE CURRENT_TIMESTAMP(3)` | — |

### 2. `user_daily_activity` (日活明细记录)

| Column | Type | Nullable | Default | Constraints / Validation | Spec Trace |
|--------|------|----------|---------|--------------------------|------------|
| `active_date` | `DATE` | NO | — | Composite PK `(active_date, user_id)` | FR-023, SC-007 |
| `user_id` | `BIGINT` | NO | — | `FK -> users(id)` | FR-023 |

*Purpose*: Written once per user per day via `INSERT IGNORE` so historical DAU trends over 7/30-day ranges remain exact (`0%` discrepancy per SC-007).

### 3. `admins` (后台管理员)

| Column | Type | Nullable | Default | Constraints / Validation | Spec Trace |
|--------|------|----------|---------|--------------------------|------------|
| `id` | `BIGINT` | NO | `AUTO_INCREMENT` | `PRIMARY KEY` | FR-002 |
| `username` | `VARCHAR(32)` | NO | — | `UNIQUE`, length 3–32 chars | FR-002 |
| `password_hash` | `VARCHAR(100)` | NO | — | BCrypt hash | FR-002 |
| `status` | `ENUM('ACTIVE','DISABLED')` | NO | `'ACTIVE'` | Admin status | Key Entity: Admin |
| `created_at` | `DATETIME(3)` | NO | `CURRENT_TIMESTAMP(3)` | Immutable | Key Entity: Admin |

### 4. `style_templates` (AI 风格模板)

| Column | Type | Nullable | Default | Constraints / Validation | Spec Trace |
|--------|------|----------|---------|--------------------------|------------|
| `id` | `BIGINT` | NO | `AUTO_INCREMENT` | `PRIMARY KEY` | FR-018 |
| `name` | `VARCHAR(64)` | NO | — | `UNIQUE`, length 1–64 chars | FR-018 |
| `cover_image_url` | `VARCHAR(255)` | NO | — | Non-blank image URL | FR-018 |
| `style_prompt` | `VARCHAR(500)` | NO | — | Style description/prompt guidance, 1–500 chars | FR-018 |
| `sort_order` | `INT` | NO | `0` | Ascending display priority | FR-018 |
| `status` | `ENUM('ENABLED','DISABLED')` | NO | `'ENABLED'` | Controls visibility in creator studio | FR-004, FR-018 |
| `created_at` | `DATETIME(3)` | NO | `CURRENT_TIMESTAMP(3)` | Immutable | — |
| `updated_at` | `DATETIME(3)` | NO | `CURRENT_TIMESTAMP(3)` | `ON UPDATE CURRENT_TIMESTAMP(3)` | FR-018 |

*Index*: `idx_style_status_sort (status, sort_order, id)`.

### 5. `works` (创作作品)

| Column | Type | Nullable | Default | Constraints / Validation | Spec Trace |
|--------|------|----------|---------|--------------------------|------------|
| `id` | `BIGINT` | NO | `AUTO_INCREMENT` | `PRIMARY KEY` | FR-014 |
| `user_id` | `BIGINT` | NO | — | `FK -> users(id)` | Key Entity: Work |
| `work_type` | `ENUM('STYLE_IMAGE','WHITEBOARD_IMAGE','CREATIVE_TEXT')` | NO | — | Discriminator | FR-014, FR-016 |
| `title` | `VARCHAR(100)` | NO | — | Length 1–100 chars | FR-009, FR-014 |
| `image_url` | `VARCHAR(255)` | YES | `NULL` | Required when `work_type != 'CREATIVE_TEXT'` | FR-004, FR-013 |
| `text_content` | `TEXT` | YES | `NULL` | Required when `work_type == 'CREATIVE_TEXT'` | FR-008, FR-009 |
| `source_image_url` | `VARCHAR(255)` | YES | `NULL` | Required when `work_type == 'STYLE_IMAGE'` | FR-004 |
| `style_template_id` | `BIGINT` | YES | `NULL` | `FK -> style_templates(id)`, set for `STYLE_IMAGE` | FR-004 |
| `text_category` | `ENUM('STORY','COPYWRITING')` | YES | `NULL` | Required when `work_type == 'CREATIVE_TEXT'` | FR-008 |
| `keywords` | `VARCHAR(100)` | YES | `NULL` | Comma-joined 1–5 keywords, set for `CREATIVE_TEXT` | FR-008 |
| `review_status` | `ENUM('PRIVATE','PENDING','APPROVED','REJECTED')` | NO | `'PRIVATE'` | Moderation state machine | FR-014, FR-015 |
| `reject_reason` | `VARCHAR(200)` | YES | `NULL` | Required (1–200 chars) iff `review_status == 'REJECTED'` | FR-015 |
| `like_count` | `INT` | NO | `0` | `CHECK (like_count >= 0)` | FR-017 |
| `comment_count` | `INT` | NO | `0` | `CHECK (comment_count >= 0)` | FR-017 |
| `published_at` | `DATETIME(3)` | YES | `NULL` | Set when transitioning to `APPROVED` | FR-016 |
| `created_at` | `DATETIME(3)` | NO | `CURRENT_TIMESTAMP(3)` | Immutable | FR-023 |
| `updated_at` | `DATETIME(3)` | NO | `CURRENT_TIMESTAMP(3)` | `ON UPDATE CURRENT_TIMESTAMP(3)` | — |

*Indexes*:
- `idx_works_user_created (user_id, created_at DESC)`
- `idx_works_gallery_time (review_status, work_type, published_at DESC)`
- `idx_works_gallery_likes (review_status, work_type, like_count DESC)`

*State Transitions (`review_status`)*:
- `PRIVATE` → `PENDING` (creator submits for gallery publication)
- `REJECTED` → `PENDING` (creator resubmits after edit/revision; clears `reject_reason`)
- `PENDING` → `APPROVED` (admin approves; sets `published_at = NOW()`)
- `PENDING` → `REJECTED` (admin rejects; requires non-empty `reject_reason` 1–200 chars)
- Gallery queries **MUST** filter `review_status = 'APPROVED'`.

### 6. `work_likes` (作品点赞)

| Column | Type | Nullable | Default | Constraints / Validation | Spec Trace |
|--------|------|----------|---------|--------------------------|------------|
| `id` | `BIGINT` | NO | `AUTO_INCREMENT` | `PRIMARY KEY` | FR-017 |
| `work_id` | `BIGINT` | NO | — | `FK -> works(id)` | FR-017 |
| `user_id` | `BIGINT` | NO | — | `FK -> users(id)` | FR-017 |
| `created_at` | `DATETIME(3)` | NO | `CURRENT_TIMESTAMP(3)` | Immutable | — |

*Unique Constraint*: `uk_work_like (work_id, user_id)` guarantees one active like per user per work.

### 7. `work_comments` (作品评论)

| Column | Type | Nullable | Default | Constraints / Validation | Spec Trace |
|--------|------|----------|---------|--------------------------|------------|
| `id` | `BIGINT` | NO | `AUTO_INCREMENT` | `PRIMARY KEY` | FR-017 |
| `work_id` | `BIGINT` | NO | — | `FK -> works(id)` | FR-017 |
| `user_id` | `BIGINT` | NO | — | `FK -> users(id)` | FR-017 |
| `content` | `VARCHAR(300)` | NO | — | Trimmed length 1–300 chars | FR-017 |
| `created_at` | `DATETIME(3)` | NO | `CURRENT_TIMESTAMP(3)` | Immutable | FR-017 |

*Index*: `idx_comment_work_created (work_id, created_at ASC)`.

### 8. `whiteboard_rooms` (协作白板房间)

| Column | Type | Nullable | Default | Constraints / Validation | Spec Trace |
|--------|------|----------|---------|--------------------------|------------|
| `id` | `BIGINT` | NO | `AUTO_INCREMENT` | `PRIMARY KEY` | FR-010 |
| `room_code` | `VARCHAR(12)` | NO | — | `UNIQUE`, 8-char alphanumeric uppercase | FR-010 |
| `creator_user_id` | `BIGINT` | NO | — | `FK -> users(id)` | Key Entity |
| `max_participants` | `TINYINT` | NO | `6` | `CHECK (max_participants BETWEEN 2 AND 6)` | FR-010 |
| `status` | `ENUM('ACTIVE','CLOSED')` | NO | `'ACTIVE'` | Lifecycle state | FR-010 |
| `last_activity_at` | `DATETIME(3)` | NO | `CURRENT_TIMESTAMP(3)` | Used for 30-min idle auto-close | Spec Assumption |
| `created_at` | `DATETIME(3)` | NO | `CURRENT_TIMESTAMP(3)` | Immutable | — |
| `closed_at` | `DATETIME(3)` | YES | `NULL` | Set when `status` becomes `CLOSED` | — |

*In-Memory Runtime State (`RoomRuntimeState`, non-persisted)*:
- `roomCode`: String
- `activeSessions`: `Map<String, ParticipantSession>` (max size = `max_participants`, reject join with `ROOM_FULL` when full)
- `strokes`: `List<StrokeRecord>` (server-assigned monotonic `seq`, supports atomic append, undo-last-stroke by actor or top stroke, and clear)

### 9. `recharge_packages` (点数充值套餐)

| Column | Type | Nullable | Default | Constraints / Validation | Spec Trace |
|--------|------|----------|---------|--------------------------|------------|
| `id` | `BIGINT` | NO | `AUTO_INCREMENT` | `PRIMARY KEY` | FR-019 |
| `name` | `VARCHAR(64)` | NO | — | Length 1–64 chars | FR-019 |
| `price_cents` | `INT` | NO | — | `CHECK (price_cents > 0)` | FR-019 |
| `credits` | `INT` | NO | — | `CHECK (credits > 0)` | FR-019 |
| `status` | `ENUM('ENABLED','DISABLED')` | NO | `'ENABLED'` | Package availability | FR-019 |
| `sort_order` | `INT` | NO | `0` | Ascending display order | FR-019 |

### 10. `recharge_orders` (充值订单)

| Column | Type | Nullable | Default | Constraints / Validation | Spec Trace |
|--------|------|----------|---------|--------------------------|------------|
| `id` | `BIGINT` | NO | `AUTO_INCREMENT` | `PRIMARY KEY` | FR-021 |
| `order_no` | `VARCHAR(40)` | NO | — | `UNIQUE`, generated platform order ID | FR-021 |
| `user_id` | `BIGINT` | NO | — | `FK -> users(id)` | FR-021 |
| `package_id` | `BIGINT` | NO | — | `FK -> recharge_packages(id)` | FR-019 |
| `package_name` | `VARCHAR(64)` | NO | — | Snapshot at creation | US5-4 |
| `amount_cents` | `INT` | NO | — | `CHECK (amount_cents > 0)` | FR-021 |
| `credits` | `INT` | NO | — | `CHECK (credits > 0)` | FR-021 |
| `status` | `ENUM('PENDING','PAID','CANCELLED')` | NO | `'PENDING'` | Payment state machine | FR-021 |
| `trade_no` | `VARCHAR(64)` | YES | `NULL` | `UNIQUE`, third-party payment transaction ID | FR-021 |
| `created_at` | `DATETIME(3)` | NO | `CURRENT_TIMESTAMP(3)` | Immutable | FR-021 |
| `paid_at` | `DATETIME(3)` | YES | `NULL` | Set atomically on `PENDING -> PAID` | FR-021 |

*Indexes*:
- `idx_orders_user_created (user_id, created_at DESC)`
- `idx_orders_status_created (status, created_at DESC)`

*Idempotency Rule*: Callback handler runs `UPDATE recharge_orders SET status='PAID', trade_no=:tradeNo, paid_at=NOW(3) WHERE order_no=:orderNo AND status='PENDING'`; only when `affectedRows == 1` does the same DB transaction execute `UPDATE users SET credits = credits + :credits WHERE id = :userId`.

### 11. `ai_call_logs` (AI 调用监控记录)

| Column | Type | Nullable | Default | Constraints / Validation | Spec Trace |
|--------|------|----------|---------|--------------------------|------------|
| `id` | `BIGINT` | NO | `AUTO_INCREMENT` | `PRIMARY KEY` | FR-022 |
| `user_id` | `BIGINT` | NO | — | `FK -> users(id)` | FR-022 |
| `capability` | `ENUM('STYLE_TRANSFER','TEXT_CREATIVE','DESIGN_ADVICE')` | NO | — | AI capability category | FR-022, FR-023 |
| `status` | `ENUM('SUCCESS','FAILED')` | NO | — | Outcome | FR-022, FR-023 |
| `duration_ms` | `INT` | NO | — | `CHECK (duration_ms >= 0)` | FR-022 |
| `error_summary` | `VARCHAR(255)` | YES | `NULL` | Populated iff `status == 'FAILED'` | FR-022 |
| `credits_charged` | `INT` | NO | — | `2` (`STYLE_TRANSFER` success), `1` (`TEXT_CREATIVE` / `DESIGN_ADVICE` success), `0` (failure) | FR-020, FR-022 |
| `created_at` | `DATETIME(3)` | NO | `CURRENT_TIMESTAMP(3)` | Immutable | FR-022, FR-023 |

*Indexes*:
- `idx_aicall_created_cap_status (created_at, capability, status)` (supports exact `today` / `7d` / `30d` dashboard aggregation).

---

## Constants & Seed Data (Flyway Migration `V2__seed_defaults.sql`)

- **Initial Free Credits**: `20` per newly registered user.
- **Capability Credit Costs**:
  - `STYLE_TRANSFER`: `2` credits
  - `TEXT_CREATIVE`: `1` credit
  - `DESIGN_ADVICE`: `1` credit
- **Preset Recharge Packages**:
  - Starter Pack (`体验包`): `¥9.90` (`990` cents) → `50` credits
  - Creator Pack (`创作包`): `¥29.90` (`2990` cents) → `180` credits
  - Studio Pack (`灵感专业包`): `¥69.90` (`6990` cents) → `500` credits
- **Preset Style Templates** (initial enabled catalog): e.g. `赛博霓虹`, `吉卜力水彩`, `浮世绘版画`, `复古胶片`, `二次元插画`.
- **Default Admin Account**: Seeded via Flyway or startup initializer from environment config (`ADMIN_INIT_USERNAME` / `ADMIN_INIT_PASSWORD` with BCrypt hash).

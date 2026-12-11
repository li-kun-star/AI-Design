# Phase 0 Research & Architecture Decisions: AI-Design 智能创意设计与实时协作平台

**Feature**: `001-ai-creative-platform` | **Date**: 2026-12-11

## 1. Backend Framework & Build Tool

- **Decision**: Java 17 LTS + Spring Boot 3.3.x + Maven, organized as a single modular monolith (`backend/`) with domain packages (`auth`, `user`, `style`, `work`, `ai`, `whiteboard`, `gallery`, `payment`, `admin`).
- **Rationale**: User explicitly requires Java 17 + Spring Boot. Spring Boot 3.3.x natively targets Java 17+, provides production-ready Spring Web, Spring Security, Spring Validation, Spring WebSocket, `RestClient`, and Actuator/Micrometer Prometheus integration out of the box. A modular monolith satisfies all functional requirements without distributed RPC or microservice overhead (aligned with Constitution Principle II: Minimal Viable).
- **Alternatives considered**:
  - Spring Cloud microservices: Rejected due to excessive operational complexity and cross-service transaction overhead for a single-team MVP.
  - Gradle: Viable, but Maven (`pom.xml`) has simpler convention-over-configuration tooling in standard Java 17 Spring Boot templates.

## 2. Database & Persistence Layer

- **Decision**: MySQL 8.0 (`utf8mb4_unicode_ci`) + Flyway schema migrations + Spring Data JPA (Hibernate) with optimistic locking / conditional updates where needed.
- **Rationale**: User explicitly specifies MySQL. Flyway provides a single source of truth for exact DDL constraints (`NOT NULL`, `UNIQUE`, `CHECK`/enum types, foreign keys, indexes), while Spring Data JPA maps directly to strongly typed Java entities without redundant XML mappers. Combined with Bean Validation on API DTOs, this enforces Constitution Principle I (Clear Data Constraints).
- **Alternatives considered**:
  - MyBatis-Plus: Good SQL control, but requires separate schema management and more boilerplate for standard CRUD and transactional state transitions.
  - Adding Redis for caching/sessions: Rejected per Constitution Principle II (YAGNI). Single-node JWT auth, MySQL persistence, and in-memory WebSocket room state eliminate the need for Redis in MVP.

## 3. Authentication & Dual-Portal Access Control

- **Decision**: Stateless Bearer JWT (`HS256` signed with environment-configured secret) managed via Spring Security, issuing role-scoped tokens (`ROLE_USER` for Web Creator Client, `ROLE_ADMIN` for Web Admin Console) with BCrypt password hashing.
- **Rationale**: `FR-001` and `FR-002` require separate login credentials and strict isolation between creator accounts and admin operators. Checking `User.status == ACTIVE` on creator requests (and rejecting `DISABLED` users at boundary filters/interceptors) cleanly enforces `FR-003` across REST and WebSocket handshakes without server-side session storage.
- **Alternatives considered**:
  - Cookie/Session auth with Spring Session: Rejected because stateless JWT works uniformly across REST APIs and WebSocket upgrade handshakes (via token query parameter or `Sec-WebSocket-Protocol` / initial auth handshake) without sticky sessions.
  - Complex RBAC role/permission tables: Rejected per Spec Assumptions and Constitution II (only one `USER` role and one `ADMIN` role exist).

## 4. Frontend Architecture (Unified Vue 3 SPA)

- **Decision**: Single Vue 3 + TypeScript + Vite application (`frontend/`) using Pinia, Vue Router, Element Plus, and ECharts, divided into two isolated route trees and layout shells: Creator Portal (`/`, `/studio`, `/text-workshop`, `/whiteboard`, `/gallery`, `/works`, `/recharge`) and Admin Portal (`/admin/login`, `/admin/dashboard`, `/admin/users`, `/admin/works`, `/admin/styles`, `/admin/orders`).
- **Rationale**: User specifies Vue. Keeping Creator and Admin views in one TypeScript + Vite repository allows sharing strict API contract types, HTTP client wrappers, and error handling while enforcing separate Pinia auth stores (`creatorAuth`, `adminAuth`) and route guards.
- **Alternatives considered**:
  - Two separate Vue repositories (`frontend-creator/` and `frontend-admin/`): Rejected due to duplicated build configuration, duplicated DTO TypeScript interfaces, and double dev-server/deployment maintenance.

## 5. Real-Time Collaborative Whiteboard

- **Decision**: Spring WebSocket (`TextWebSocketHandler` over `/ws/whiteboard/{roomCode}`) using a strongly typed JSON message protocol, paired with an in-memory `ConcurrentHashMap<String, RoomRuntimeState>` stroke buffer and MySQL `whiteboard_rooms` metadata persistence; frontend renders on HTML5 `<canvas>`.
- **Rationale**: User specifies WebSocket for real-time collaboration. Raw WebSocket with typed JSON messages (`JOIN_ACK`, `STROKE_APPEND`, `STROKE_UNDO`, `CANVAS_CLEAR`, `STATE_SYNC`, `ROOM_CLOSED`, `ERROR`) avoids STOMP/SockJS framing overhead, keeps per-stroke broadcast latency well under the 500 ms target (`SC-004`), and supports deterministic server-sequenced ordering (`seq` assigned by room lock/actor) so all 2–6 participants converge to the exact same canvas state on concurrent drawing, undo, clear, or reconnect (`FR-010`–`FR-012`). Idle rooms (>30 minutes with 0 active connections) are auto-closed by a lightweight scheduled cleanup task.
- **Alternatives considered**:
  - STOMP over SockJS: Unnecessary protocol complexity for modern browsers that natively support WebSocket (`FR-010`–`FR-012`).
  - Persisting every individual stroke row to MySQL: Rejected because high-frequency pointer events would cause unnecessary DB write amplification; only room metadata is persisted in MySQL, and saved works export the final raster PNG (`FR-013`).

## 6. AIGC Capabilities & Credit Transaction Semantics

- **Decision**:
  - **Text Creative Generation (`FR-008`) & Smart Design Assistant (`FR-006`)**: Spring `RestClient` calling OpenAI-compatible Chat Completions API (configurable `ai.text.base-url`, `ai.text.api-key`, `ai.text.model`, e.g., DeepSeek API) with strict JSON schema prompting for color palette + composition suggestions.
  - **Image Style Transfer (`FR-004`, `FR-005`)**: Single `AiImageClient` HTTP adapter calling configurable AIGC image-to-image/ControlNet endpoint (`ai.image.base-url`, `ai.image.api-key`, strength/structure-preservation parameters).
  - **Billing & Fail-Fast Semantics (`FR-020`, `FR-022`)**: Reserve/deduct user credits atomically in MySQL (`UPDATE users SET credits = credits - ? WHERE id = ? AND credits >= ? AND status = 'ACTIVE'`), execute external AI call outside the DB transaction (with explicit timeout), and on failure/timeout immediately refund credits in a compensating transaction while recording `AiCallLog` (`SUCCESS`/`FAILED`, latency ms, error summary) and Micrometer metrics.
- **Rationale**: Holding a DB transaction open during multi-second external AI HTTP calls exhausts connection pools. Pre-deducting atomically prevents concurrent double-spending when balance is low, while automatic compensating refund on failure guarantees zero lost credits (`FR-020`) and fails fast (`Constitution III`).
- **Alternatives considered**:
  - Post-call deduction only: Vulnerable to race conditions where concurrent requests bypass balance checks.
  - Generic multi-provider plugin registry: Rejected per Constitution II (only one configured endpoint per capability is needed).

## 7. File Storage & One-Click Preset Export

- **Decision**: Local filesystem storage directory (`storage.upload-dir`, configurable via env/YAML) exposed via authenticated/static `/api/files/{category}/{filename}` endpoints, combined with backend Java 2D (`BufferedImage` / `Graphics2D`) export processing (`POST /api/works/{id}/export`) for 9:16 wallpaper, 1:1 avatar frame with built-in PNG overlay borders, and 3:4 / 1:1 social media crops.
- **Rationale**: Storing files on local disk avoids external OSS/MinIO infrastructure in MVP. Processing preset exports on the backend produces deterministic, verifiable image dimensions (`1080x1920`, `1024x1024` with frame overlay, `1080x1440` / `1080x1080`) and is directly covered by backend integration tests (`FR-007`).
- **Alternatives considered**:
  - Client-side Canvas export only: Harder to validate consistently in backend API tests and duplicates frame assets across environments.

## 8. Third-Party Payment & Idempotent Settlement

- **Decision**: `PaymentGateway` adapter supporting configured third-party payment API (plus an explicit `sandbox` mode for test/training environments per Spec Assumptions) with signed callback endpoint `POST /api/payments/callback`. Order settlement uses a single MySQL transaction executing `UPDATE recharge_orders SET status = 'PAID', trade_no = ?, paid_at = NOW() WHERE order_no = ? AND status = 'PENDING'`; only when `affectedRows == 1` does the transaction credit `users.credits`.
- **Rationale**: Conditional atomic state transition (`PENDING -> PAID`) guarantees 100% idempotency against duplicate/concurrent callbacks (`FR-021`, `SC-005`) without distributed locks.
- **Alternatives considered**:
  - Read-then-write check in Java memory: Vulnerable to race conditions under simultaneous duplicate webhook deliveries.

## 9. Observability: Prometheus + Grafana & Admin Dashboard

- **Decision**: Dual-track cohesive observability:
  1. **Prometheus + Grafana (`monitoring/`)**: Spring Boot Actuator exposes `/actuator/prometheus` via Micrometer (`ai_design_ai_calls_total{capability,status}`, `ai_design_ai_call_duration_seconds{capability}`, `ai_design_active_users_daily`, `ai_design_works_created_total{type}`, `ai_design_recharge_orders_total{status}`, `ai_design_whiteboard_rooms_active`, plus standard JVM/HTTP/HikariCP metrics). Prometheus scrapes `/actuator/prometheus` every 15s, and Grafana provisions a pre-configured `AI-Design Platform Overview` dashboard visualizing AI call volume, capability breakdown, success rate, P95 latency, DAU gauge/trend, and service health.
  2. **Admin Web Dashboard (`FR-023`, `SC-007`)**: `GET /api/admin/dashboard/metrics?range=today|7d|30d` aggregates directly from MySQL `ai_call_logs`, `works`, and `user_daily_activity` (recorded once per user per UTC/local date via `INSERT IGNORE INTO user_daily_activity (user_id, active_date)`), guaranteeing **0% discrepancy** with transactional records (`SC-007`), and embeds/links to Grafana for deep infrastructure & Prometheus time-series monitoring.
- **Rationale**: Satisfies both the user's explicit requirement ("面板数据包括用量通过Prometheus + Grafana") and the spec's strict accuracy requirement (`SC-007`: 0% discrepancy against actual AI call logs across `today`, `7d`, `30d`, which must survive server restarts even if Prometheus local TSDB starts fresh or retention differs).
- **Alternatives considered**:
  - Querying Prometheus HTTP API directly from backend for Admin dashboard: Rejected because Prometheus rate/increase extrapolations can introduce fractional rounding discrepancies, violating `SC-007`'s 0% exact-match requirement.
  - Using MySQL only without Prometheus + Grafana: Rejected because the user explicitly requested Prometheus + Grafana for usage and panel metrics.

# Tasks: AI-Design 智能创意设计与实时协作平台

**Input**: Design documents from `specs/001-ai-creative-platform/`
**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md), [data-model.md](./data-model.md), [contracts/](./contracts/), [quickstart.md](./quickstart.md)

**Organization**: Tasks are grouped by user story (`US1`–`US6`) to enable independent implementation, testing, and incremental delivery in priority order (`P1` → `P2` → `P3` → `P4`), strictly adhering to `.specify/memory/constitution.md` (clear boundary constraints, minimal viable scope, no speculative extensions, fail-fast error handling).

## Format: `[ID] [P?] [Story?] Description with file path`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: User story phase label (`[US1]`–`[US6]`), omitted in Setup, Foundational, and Polish phases
- Exact file paths and `data-model.md` field citations are included for immediate execution

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Initialize the Java 17 + Spring Boot backend, Vue 3 + TypeScript frontend, and MySQL/Prometheus/Grafana infrastructure.

- [X] T001 Create root project directories (`backend/`, `frontend/`, `monitoring/`) and root `.gitignore` / `.env.example` documenting required environment variables per `specs/001-ai-creative-platform/plan.md`
- [X] T002 Initialize Maven Spring Boot 3.3.x project with Java 17, Spring Web, Validation, Security, Data JPA, WebSocket, Actuator, Micrometer Prometheus, Flyway, JJWT, and MySQL Connector/J in `backend/pom.xml`, `backend/src/main/java/com/aidesign/AiDesignApplication.java`, and `backend/src/main/resources/application.yml`
- [X] T003 [P] Initialize Vue 3 + TypeScript + Vite project with Pinia, Vue Router, Element Plus, ECharts, Axios, and Vitest in `frontend/package.json`, `frontend/vite.config.ts`, `frontend/tsconfig.json`, and `frontend/src/main.ts`
- [X] T004 [P] Configure MySQL 8.0, Prometheus, and Grafana local infrastructure in `monitoring/docker-compose.yml`, `monitoring/prometheus/prometheus.yml`, `monitoring/grafana/provisioning/datasources/prometheus.yml`, and `monitoring/grafana/provisioning/dashboards/dashboards.yml`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Core database schema, security/JWT isolation, shared entities, credit/audit services, Prometheus metrics, and frontend auth/routing shells required before any user story.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

- [X] T005 Create Flyway schema migration `backend/src/main/resources/db/migration/V1__init_schema.sql` defining all 11 tables and constraints per `specs/001-ai-creative-platform/data-model.md` (`users.id`, `users.username`, `users.password_hash`, `users.nickname`, `users.avatar_url`, `users.credits`, `users.status`, `users.last_active_at`, `users.created_at`, `users.updated_at`, `user_daily_activity.active_date`, `user_daily_activity.user_id`, `admins.id`, `admins.username`, `admins.password_hash`, `admins.status`, `admins.created_at`, `style_templates.id`, `style_templates.name`, `style_templates.cover_image_url`, `style_templates.style_prompt`, `style_templates.sort_order`, `style_templates.status`, `style_templates.created_at`, `style_templates.updated_at`, `works.id`, `works.user_id`, `works.work_type`, `works.title`, `works.image_url`, `works.text_content`, `works.source_image_url`, `works.style_template_id`, `works.text_category`, `works.keywords`, `works.review_status`, `works.reject_reason`, `works.like_count`, `works.comment_count`, `works.published_at`, `works.created_at`, `works.updated_at`, `work_likes.id`, `work_likes.work_id`, `work_likes.user_id`, `work_likes.created_at`, `work_comments.id`, `work_comments.work_id`, `work_comments.user_id`, `work_comments.content`, `work_comments.created_at`, `whiteboard_rooms.id`, `whiteboard_rooms.room_code`, `whiteboard_rooms.creator_user_id`, `whiteboard_rooms.max_participants`, `whiteboard_rooms.status`, `whiteboard_rooms.last_activity_at`, `whiteboard_rooms.created_at`, `whiteboard_rooms.closed_at`, `recharge_packages.id`, `recharge_packages.name`, `recharge_packages.price_cents`, `recharge_packages.credits`, `recharge_packages.status`, `recharge_packages.sort_order`, `recharge_orders.id`, `recharge_orders.order_no`, `recharge_orders.user_id`, `recharge_orders.package_id`, `recharge_orders.package_name`, `recharge_orders.amount_cents`, `recharge_orders.credits`, `recharge_orders.status`, `recharge_orders.trade_no`, `recharge_orders.created_at`, `recharge_orders.paid_at`, `ai_call_logs.id`, `ai_call_logs.user_id`, `ai_call_logs.capability`, `ai_call_logs.status`, `ai_call_logs.duration_ms`, `ai_call_logs.error_summary`, `ai_call_logs.credits_charged`, `ai_call_logs.created_at`)
- [X] T006 Create Flyway seed migration `backend/src/main/resources/db/migration/V2__seed_defaults.sql` seeding initial `style_templates` and `recharge_packages` per `specs/001-ai-creative-platform/data-model.md`, plus `backend/src/main/java/com/aidesign/auth/AdminBootstrapRunner.java` to ensure default `admins` row from environment config
- [X] T007 [P] Implement `ApiError` DTO, `DomainException` hierarchy, and fail-fast `GlobalExceptionHandler` matching `contracts/openapi.yaml` in `backend/src/main/java/com/aidesign/common/exception/ApiError.java`, `backend/src/main/java/com/aidesign/common/exception/DomainException.java`, and `backend/src/main/java/com/aidesign/common/exception/GlobalExceptionHandler.java`
- [X] T008 [P] Implement local disk file storage and static serving (`/api/files/{category}/{filename}`) with JPG/PNG/WEBP & 10 MB boundary validation in `backend/src/main/java/com/aidesign/common/storage/StorageService.java` and `backend/src/main/java/com/aidesign/common/storage/FileController.java`
- [X] T009 Implement `User`, `UserDailyActivity`, and `Admin` JPA entities and Spring Data repositories mapping `users.*`, `user_daily_activity.*`, and `admins.*` from `specs/001-ai-creative-platform/data-model.md` in `backend/src/main/java/com/aidesign/user/` and `backend/src/main/java/com/aidesign/auth/`
- [X] T010 Implement stateless JWT service, Spring Security filter chain isolating `ROLE_USER` (`/api/**` creator routes) and `ROLE_ADMIN` (`/api/admin/**` routes), active-user status check (`users.status`), and daily activity tracking (`user_daily_activity.active_date`, `users.last_active_at`) in `backend/src/main/java/com/aidesign/common/security/` and `backend/src/main/java/com/aidesign/user/UserDailyActivityService.java`
- [X] T011 Implement Creator auth (`POST /api/auth/register`, `POST /api/auth/login`), current user profile (`GET /api/users/me`), and Admin auth (`POST /api/admin/auth/login`) enforcing `AuthRequest` bounds per `contracts/openapi.yaml` and initial `users.credits` (`20`) in `backend/src/main/java/com/aidesign/auth/AuthController.java`, `backend/src/main/java/com/aidesign/auth/AdminAuthController.java`, and `backend/src/main/java/com/aidesign/user/UserController.java`
- [X] T012 [P] Implement `UserCreditService` for atomic balance deduction and compensating refund (`users.credits`, `users.status`) plus `AiCallLog` entity/repository and `AiCallAuditService` registering Micrometer metrics (`ai_design_ai_calls_total`, `ai_design_ai_call_duration_seconds`, `ai_design_credits_consumed_total`, `ai_design_active_users_today`) per `contracts/prometheus-metrics.md` and `data-model.md` (`ai_call_logs.*`) in `backend/src/main/java/com/aidesign/user/UserCreditService.java` and `backend/src/main/java/com/aidesign/ai/AiCallAuditService.java`
- [X] T013 [P] Create shared TypeScript contract types (`frontend/src/types/api.ts`), Axios client with separate Creator/Admin Bearer interceptors (`frontend/src/api/client.ts`), and `creatorAuth` / `adminAuth` Pinia stores (`frontend/src/stores/creatorAuth.ts`, `frontend/src/stores/adminAuth.ts`)
- [X] T014 Create Vue Router configuration (`frontend/src/router/index.ts`), layout shells (`frontend/src/layouts/CreatorLayout.vue`, `frontend/src/layouts/AdminLayout.vue`), Creator login/register page (`frontend/src/views/creator/LoginView.vue`), and Admin login page (`frontend/src/views/admin/AdminLoginView.vue`)

**Checkpoint**: Foundation ready — database schema, dual-portal auth, atomic credits, Prometheus metrics, and Vue layout shells are operational; user story phases can now proceed.

---

## Phase 3: User Story 1 - AI 图像风格迁移与智能设计导出 (Priority: P1) 🎯 MVP

**Goal**: Creators log in, upload an image (JPG/PNG/WEBP <= 10 MB), apply an enabled style template with composition preservation, view structured AI color palettes and composition tips, and one-click export works to mobile wallpaper (9:16), avatar frame (1:1 with overlay), or social media ratios (3:4 / 1:1).

**Independent Test**: Register/login on Web Creator Portal (20 credits), upload a compliant image and run style transfer (18 credits left), fetch smart design advice (17 credits left), export 9:16 wallpaper, 1:1 framed avatar, and 3:4/1:1 social images, and verify an invalid upload (>10 MB or wrong format) fails before deducting credits.

- [X] T015 [P] [US1] Create `StyleTemplate` and `Work` JPA entities and repositories mapping `style_templates.*` and `works.*` from `specs/001-ai-creative-platform/data-model.md` in `backend/src/main/java/com/aidesign/style/StyleTemplate.java`, `backend/src/main/java/com/aidesign/style/StyleTemplateRepository.java`, `backend/src/main/java/com/aidesign/work/Work.java`, and `backend/src/main/java/com/aidesign/work/WorkRepository.java`
- [X] T016 [P] [US1] Implement `StyleController` (`GET /api/styles` returning `ENABLED` templates ordered by `style_templates.sort_order`) in `backend/src/main/java/com/aidesign/style/StyleController.java`
- [X] T017 [P] [US1] Implement `AiImageClient` (composition-preserving image-to-image REST adapter) and `AiTextClient` (OpenAI-compatible structured JSON color/composition client) in `backend/src/main/java/com/aidesign/ai/AiImageClient.java` and `backend/src/main/java/com/aidesign/ai/AiTextClient.java`
- [X] T018 [US1] Implement `AiStudioService` & `AiController` (`POST /api/ai/style-transfer` deducting 2 credits and saving `works.work_type = STYLE_IMAGE` with `works.source_image_url`, `works.style_template_id`, `works.image_url`, `works.title`; `POST /api/ai/design-advice` deducting 1 credit and returning 3–5 colors + <=3 tips; auto-refund + `AiCallAuditService` on failure; Micrometer `ai_design_works_created_total`) in `backend/src/main/java/com/aidesign/ai/AiStudioService.java` and `backend/src/main/java/com/aidesign/ai/AiController.java`
- [X] T019 [P] [US1] Add preset PNG avatar frame overlays (`CLASSIC_GOLD.png`, `NEON_GLOW.png`, `MINIMAL_WHITE.png`) in `backend/src/main/resources/frames/` and implement `WorkExportService` (`Graphics2D` crop/resize/overlay for `WALLPAPER_9_16`, `AVATAR_FRAME_1_1`, `SOCIAL_3_4`, `SOCIAL_1_1`) in `backend/src/main/java/com/aidesign/work/WorkExportService.java`
- [X] T020 [US1] Implement `WorkService` & `WorkController` endpoints (`GET /api/works/mine` filtered by `works.user_id` and optional `works.work_type`, `POST /api/works/{id}/export`) in `backend/src/main/java/com/aidesign/work/WorkService.java` and `backend/src/main/java/com/aidesign/work/WorkController.java`
- [X] T021 [P] [US1] Create Creator Studio and Works API modules in `frontend/src/api/studio.ts` and `frontend/src/api/works.ts`
- [X] T022 [US1] Implement `StudioView.vue` (upload validation for JPG/PNG/WEBP <= 10 MB, enabled style selector, style-transfer preview, AI palette swatch + composition tips drawer) in `frontend/src/views/creator/StudioView.vue`
- [X] T023 [US1] Implement `ExportModal.vue` and `MyWorksView.vue` (personal works list, preset ratio/frame selector, PNG download trigger) in `frontend/src/components/ExportModal.vue` and `frontend/src/views/creator/MyWorksView.vue`

**Checkpoint**: User Story 1 is independently functional and testable as the core MVP.

---

## Phase 4: User Story 2 - AI 文本创意坊 (Priority: P2)

**Goal**: Creators select `STORY` or `COPYWRITING`, enter 1–5 keywords (plus optional context note), generate Chinese creative text (1 credit), copy/regenerate, and save text works to My Works.

**Independent Test**: Submit valid `STORY` and `COPYWRITING` requests in Text Workshop (verifying 1-credit deduction per generation), test empty/oversized keyword rejection with zero credit loss, copy output, and save a text work to `My Works`.

- [X] T024 [P] [US2] Create `TextCreativeRequest` and `TextCreativeSaveRequest` DTOs enforcing `works.text_category`, `works.keywords`, `works.title`, and `works.text_content` constraints per `specs/001-ai-creative-platform/data-model.md` and `contracts/openapi.yaml` in `backend/src/main/java/com/aidesign/ai/dto/TextCreativeRequest.java` and `backend/src/main/java/com/aidesign/work/dto/TextCreativeSaveRequest.java`
- [X] T025 [US2] Implement `AiTextCreativeService` & `POST /api/ai/text-creative` endpoint (1-credit deduct/refund + `AiCallAuditService` logging `TEXT_CREATIVE`) in `backend/src/main/java/com/aidesign/ai/AiTextCreativeService.java` and `backend/src/main/java/com/aidesign/ai/AiController.java`
- [X] T026 [US2] Add `POST /api/works/text` endpoint saving `works.work_type = CREATIVE_TEXT` (`works.text_category`, `works.keywords`, `works.title`, `works.text_content`) and incrementing `ai_design_works_created_total` in `backend/src/main/java/com/aidesign/work/WorkService.java` and `backend/src/main/java/com/aidesign/work/WorkController.java`
- [X] T027 [US2] Implement `TextWorkshopView.vue` (category switch, 1–5 keyword tag input with length validation, regenerate, clipboard copy, save modal) and add text-work preview support to `MyWorksView.vue` in `frontend/src/views/creator/TextWorkshopView.vue` and `frontend/src/views/creator/MyWorksView.vue`

**Checkpoint**: User Story 2 works independently alongside User Story 1.

---

## Phase 5: User Story 3 - 实时协作白板共创 (Priority: P2)

**Goal**: Creators create a whiteboard room (2–6 participants), share an invite link or room code, draw/erase/undo/clear in real time via WebSocket with reconnect state recovery, and save canvas snapshots as `WHITEBOARD_IMAGE` works.

**Independent Test**: Open two creator sessions, create a room in session A, join via room code/link in session B, draw & undo strokes verifying <500 ms sync, reconnect session B verifying full stroke restore (`STATE_SYNC`), enforce `ROOM_FULL` / `ROOM_CLOSED` rejection, and save canvas snapshot to `My Works`.

- [X] T028 [P] [US3] Create `WhiteboardRoom` JPA entity and repository mapping `whiteboard_rooms.*` (`whiteboard_rooms.id`, `whiteboard_rooms.room_code`, `whiteboard_rooms.creator_user_id`, `whiteboard_rooms.max_participants`, `whiteboard_rooms.status`, `whiteboard_rooms.last_activity_at`, `whiteboard_rooms.created_at`, `whiteboard_rooms.closed_at`) per `specs/001-ai-creative-platform/data-model.md` in `backend/src/main/java/com/aidesign/whiteboard/WhiteboardRoom.java` and `backend/src/main/java/com/aidesign/whiteboard/WhiteboardRoomRepository.java`
- [X] T029 [US3] Implement `RoomRuntimeRegistry` (thread-safe in-memory room session & monotonic `seq` stroke list, capacity check, undo/clear mutations, idle 30-min auto-close scheduler, Micrometer gauges `ai_design_whiteboard_rooms_active` & `ai_design_whiteboard_participants_active`) in `backend/src/main/java/com/aidesign/whiteboard/RoomRuntimeRegistry.java`
- [X] T030 [US3] Implement `WhiteboardWebSocketHandler` and `WebSocketConfig` at `/ws/whiteboard/{roomCode}` enforcing JWT + `users.status` + `whiteboard_rooms.status` + `max_participants` handshake rules and all JSON frame types per `contracts/whiteboard-ws.md` in `backend/src/main/java/com/aidesign/whiteboard/WhiteboardWebSocketHandler.java` and `backend/src/main/java/com/aidesign/whiteboard/WebSocketConfig.java`
- [X] T031 [US3] Implement `WhiteboardController` (`POST /api/whiteboard/rooms`, `GET /api/whiteboard/rooms/{roomCode}`, `POST /api/whiteboard/rooms/{roomCode}/snapshot` saving `works.work_type = WHITEBOARD_IMAGE`, `POST /api/whiteboard/rooms/{roomCode}/close` creator-only) in `backend/src/main/java/com/aidesign/whiteboard/WhiteboardController.java`
- [X] T032 [P] [US3] Create whiteboard REST & WebSocket client composable (`frontend/src/api/whiteboard.ts`, `frontend/src/composables/useWhiteboardSocket.ts`) implementing `contracts/whiteboard-ws.md`
- [X] T033 [US3] Implement `WhiteboardCanvas.vue` (HTML5 `<canvas>` color picker, line width slider, pen/eraser tools, undo, clear, remote stroke replay) and `WhiteboardView.vue` (room creation, shareable code/invite URL, participant badges, save snapshot to My Works, close room) in `frontend/src/components/WhiteboardCanvas.vue` and `frontend/src/views/creator/WhiteboardView.vue`

**Checkpoint**: User Story 3 real-time collaborative whiteboard is independently testable.

---

## Phase 6: User Story 4 - 灵感画廊与社区互动 (Priority: P3)

**Goal**: Creators submit personal works for moderation (`PRIVATE`/`REJECTED` → `PENDING`), browse `APPROVED` works in the Inspiration Gallery filtered by type and sorted by time or likes, and toggle likes or post comments (1–300 chars).

**Independent Test**: Submit a personal work for review (`PENDING`, hidden from gallery), simulate/execute approval to `APPROVED`, browse gallery by category/sort, toggle like without duplicates, and submit comments verifying `like_count` and `comment_count`.

- [X] T034 [P] [US4] Create `WorkLike` and `WorkComment` JPA entities and repositories mapping `work_likes.*` and `work_comments.*` (`work_likes.id`, `work_likes.work_id`, `work_likes.user_id`, `work_likes.created_at`, `work_comments.id`, `work_comments.work_id`, `work_comments.user_id`, `work_comments.content`, `work_comments.created_at`) per `specs/001-ai-creative-platform/data-model.md` in `backend/src/main/java/com/aidesign/gallery/WorkLike.java`, `backend/src/main/java/com/aidesign/gallery/WorkLikeRepository.java`, `backend/src/main/java/com/aidesign/gallery/WorkComment.java`, and `backend/src/main/java/com/aidesign/gallery/WorkCommentRepository.java`
- [X] T035 [US4] Add work publish submission (`POST /api/works/{id}/publish` enforcing `works.review_status` transition `PRIVATE`/`REJECTED` → `PENDING` and clearing `works.reject_reason`) in `backend/src/main/java/com/aidesign/work/WorkService.java` and `backend/src/main/java/com/aidesign/work/WorkController.java`
- [X] T036 [US4] Implement `GalleryService` & `GalleryController` (`GET /api/gallery/works` strictly filtering `works.review_status = APPROVED` and sorting by `works.published_at` or `works.like_count`, `GET /api/gallery/works/{id}`, `POST /api/gallery/works/{id}/like` atomic toggle updating `works.like_count`, `GET/POST /api/gallery/works/{id}/comments` updating `works.comment_count`) in `backend/src/main/java/com/aidesign/gallery/GalleryService.java` and `backend/src/main/java/com/aidesign/gallery/GalleryController.java`
- [X] T037 [P] [US4] Create `frontend/src/api/gallery.ts` and reusable `frontend/src/components/WorkCard.vue`
- [X] T038 [US4] Implement `GalleryView.vue` (type filter `ALL/IMAGE/TEXT`, sort switch `LATEST/MOST_LIKED`, detail drawer with like toggle & comment thread) and add publish action & review status/reject-reason display to `MyWorksView.vue` in `frontend/src/views/creator/GalleryView.vue` and `frontend/src/views/creator/MyWorksView.vue`

**Checkpoint**: User Story 4 community publishing and interaction flow is independently testable.

---

## Phase 7: User Story 5 - 额度充值与第三方支付 (Priority: P3)

**Goal**: Creators view remaining credits, select recharge packages, create orders, complete third-party/sandbox payment with strictly idempotent callback settlement, cancel unpaid orders, and view order history.

**Independent Test**: Select a recharge package, create order (`PENDING`), invoke signed payment callback twice with identical `orderNo` and `tradeNo`, confirm order becomes `PAID` and credits increase exactly once, and test order cancellation (`CANCELLED`) leaving credits unchanged.

- [X] T039 [P] [US5] Create `RechargePackage` and `RechargeOrder` JPA entities and repositories mapping `recharge_packages.*` and `recharge_orders.*` from `specs/001-ai-creative-platform/data-model.md` in `backend/src/main/java/com/aidesign/payment/RechargePackage.java`, `backend/src/main/java/com/aidesign/payment/RechargePackageRepository.java`, `backend/src/main/java/com/aidesign/payment/RechargeOrder.java`, and `backend/src/main/java/com/aidesign/payment/RechargeOrderRepository.java`
- [X] T040 [P] [US5] Implement `PaymentGateway` adapter (supporting configurable live gateway or sandbox checkout URL + HMAC callback signature helper) in `backend/src/main/java/com/aidesign/payment/PaymentGateway.java`
- [X] T041 [US5] Implement `RechargeService` (order creation snapshotting `recharge_orders.package_name`, `recharge_orders.amount_cents`, `recharge_orders.credits`, order cancellation `PENDING` → `CANCELLED`, and idempotent callback settlement executing atomic `UPDATE recharge_orders SET status='PAID', trade_no=?, paid_at=NOW(3) WHERE order_no=? AND status='PENDING'` + credit increment + Micrometer `ai_design_recharge_orders_total`) in `backend/src/main/java/com/aidesign/payment/RechargeService.java`
- [X] T042 [US5] Implement `RechargeController` (`GET /api/recharge/packages`, `POST /api/recharge/orders`, `GET /api/recharge/orders`, `POST /api/recharge/orders/{orderNo}/cancel`) and `PaymentCallbackController` (`POST /api/payments/callback`) in `backend/src/main/java/com/aidesign/payment/RechargeController.java` and `backend/src/main/java/com/aidesign/payment/PaymentCallbackController.java`
- [X] T043 [US5] Create `frontend/src/api/recharge.ts` and implement `RechargeView.vue` (balance header, package selection cards, sandbox/gateway checkout modal, order history & status polling/refresh) in `frontend/src/views/creator/RechargeView.vue`

**Checkpoint**: User Story 5 billing and idempotent recharge flow is independently testable.

---

## Phase 8: User Story 6 - 后台运营管理与 AI 调用监控看板 (Priority: P4)

**Goal**: Admins manage creator account statuses, moderate pending works with mandatory reject reasons, manage style templates, filter platform orders, and monitor exact DAU / AI usage / success rates in the Admin Dashboard and Grafana.

**Independent Test**: Login as Admin, disable/enable a user verifying blocked actions, approve/reject a pending work verifying gallery visibility, disable a style template verifying creator studio hides & rejects it, query orders by filters, verify Admin Dashboard metrics (`today`/`7d`/`30d`) match `ai_call_logs` with 0% discrepancy, and verify Grafana panel renders Prometheus metrics.

- [X] T044 [P] [US6] Implement `AdminUserController` (`GET /api/admin/users`, `PATCH /api/admin/users/{id}/status` toggling `users.status`) in `backend/src/main/java/com/aidesign/admin/AdminUserController.java`
- [X] T045 [P] [US6] Implement `AdminWorkReviewController` (`GET /api/admin/works`, `POST /api/admin/works/{id}/review` transitioning `works.review_status` to `APPROVED` with `works.published_at` or `REJECTED` requiring `works.reject_reason`) in `backend/src/main/java/com/aidesign/admin/AdminWorkReviewController.java`
- [X] T046 [P] [US6] Implement `AdminStyleController` (`GET /api/admin/styles`, `POST /api/admin/styles`, `PUT /api/admin/styles/{id}` updating `style_templates.*`) in `backend/src/main/java/com/aidesign/admin/AdminStyleController.java`
- [X] T047 [P] [US6] Implement `AdminOrderController` (`GET /api/admin/orders` filtering by `recharge_orders.order_no`, `users.username`, `recharge_orders.status`, and `recharge_orders.created_at` date range) in `backend/src/main/java/com/aidesign/admin/AdminOrderController.java`
- [X] T048 [US6] Implement `DashboardMetricsService` & `AdminDashboardController` (`GET /api/admin/dashboard/metrics?range=today|7d|30d` computing exact DAU from `user_daily_activity.active_date`, new works from `works.created_at`, and AI totals/success rates per `ai_call_logs.capability` & `ai_call_logs.status`) in `backend/src/main/java/com/aidesign/admin/DashboardMetricsService.java` and `backend/src/main/java/com/aidesign/admin/AdminDashboardController.java`
- [X] T049 [P] [US6] Provision Grafana dashboard JSON (`monitoring/grafana/dashboards/ai-design-overview.json`) visualizing AI call volume, capability breakdown, success rate, P95 latency, credits consumed, and DAU per `contracts/prometheus-metrics.md`
- [X] T050 [P] [US6] Create Admin API client module in `frontend/src/api/admin.ts`
- [X] T051 [P] [US6] Implement `AdminUsersView.vue`, `AdminWorksReviewView.vue`, `AdminStylesView.vue`, and `AdminOrdersView.vue` in `frontend/src/views/admin/`
- [X] T052 [US6] Implement `AdminDashboardView.vue` (period selector `today`/`7d`/`30d`, KPI cards, ECharts DAU & AI call trend charts, capability breakdown table, direct Grafana dashboard link) in `frontend/src/views/admin/AdminDashboardView.vue`

**Checkpoint**: User Story 6 full admin operations and Prometheus/Grafana observability are complete.

---

## Phase 9: Polish & Cross-Cutting Concerns

**Purpose**: End-to-end automated verification of critical invariants, Constitution compliance check, and full `quickstart.md` validation.

- [X] T053 [P] Add backend integration tests covering AI credit deduction/refund (`AiBillingIntegrationTest`), payment callback idempotency (`PaymentIdempotencyIntegrationTest`), gallery moderation visibility (`GalleryModerationIntegrationTest`), WebSocket room sync/capacity (`WhiteboardWsIntegrationTest`), and dashboard 0% discrepancy (`AdminDashboardAccuracyIntegrationTest`) in `backend/src/test/java/com/aidesign/`
- [X] T054 [P] Add frontend Vitest unit tests for auth route isolation, upload boundary checks, and whiteboard state reducer in `frontend/tests/`
- [X] T055 Perform Constitution audit across `backend/` and `frontend/` (confirm no speculative fields, boundary-only validation, fail-fast error mapping, and zero hardcoded secrets) and run full `specs/001-ai-creative-platform/quickstart.md` validation (`docker compose up`, `mvn test`, `npm test`, Prometheus scrape & Grafana verification)

---

## Dependencies & Execution Order

### Phase Dependencies

- **Phase 1 (Setup)**: No dependencies — start immediately.
- **Phase 2 (Foundational)**: Depends on Phase 1 — **BLOCKS all user stories (`US1`–`US6`)**.
- **Phase 3 (`US1`, P1 — MVP)**: Depends on Phase 2. Delivers core visual studio, style transfer, smart design advice, and preset export.
- **Phase 4 (`US2`, P2)**: Depends on Phase 2 (`AiTextClient`, `Work`, `AiCallAuditService`) and integrates smoothly with `MyWorksView.vue` from `US1`.
- **Phase 5 (`US3`, P2)**: Depends on Phase 2 (`Work`, JWT auth, storage). Independent of `US1`/`US2`.
- **Phase 6 (`US4`, P3)**: Depends on Phase 2 (`Work`) and `MyWorksView.vue` (`US1`) for publish entry point.
- **Phase 7 (`US5`, P3)**: Depends on Phase 2 (`UserCreditService`). Independent of `US1`–`US4`.
- **Phase 8 (`US6`, P4)**: Depends on Phase 2 (`Admin` auth, `AiCallAuditService`, `UserDailyActivity`, `StyleTemplate`, `Work`) and `RechargeOrder` (`US5` for `AdminOrderController` / `AdminOrdersView`).
- **Phase 9 (Polish)**: Depends on all desired user stories being complete.

### User Story Dependency Graph

```text
Phase 1 (Setup) ──► Phase 2 (Foundational)
                        ├──► US1 (P1: Style Transfer & Export) ──► US4 (P3: Gallery & Likes/Comments)
                        ├──► US2 (P2: Text Creative Workshop)
                        ├──► US3 (P2: WebSocket Whiteboard)
                        ├──► US5 (P3: Recharge & Payment) ──┐
                        └───────────────────────────────────┴──► US6 (P4: Admin & Prometheus/Grafana)
```

### Parallel Opportunities

- **Phase 1**: `T003` (Frontend setup) and `T004` (Docker/Prometheus/Grafana setup) run in parallel with `T002` (Backend setup).
- **Phase 2**: `T007`, `T008`, `T012`, `T013` can execute in parallel once `T005`–`T006` / `T009` schema & entities are ready.
- **After Phase 2**: `US1`, `US2`, `US3`, and `US5` can be developed in parallel by separate backend/frontend engineers.
- **Within US1**: `T015`, `T016`, `T017`, `T019`, and `T021` can run in parallel.
- **Within US6**: `T044`–`T047`, `T049`, `T050`, and `T051` can all run in parallel.

---

## Parallel Example: User Story 1 (MVP)

```bash
# Backend parallel batch (after Phase 2):
Task T015: "Create StyleTemplate and Work JPA entities and repositories"
Task T016: "Implement StyleController (GET /api/styles)"
Task T017: "Implement AiImageClient and AiTextClient"
Task T019: "Add preset avatar frames and implement WorkExportService"

# Frontend parallel start (concurrent with backend endpoints):
Task T021: "Create frontend/src/api/studio.ts and frontend/src/api/works.ts"
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete **Phase 1: Setup** (`T001`–`T004`).
2. Complete **Phase 2: Foundational** (`T005`–`T014`).
3. Complete **Phase 3: User Story 1** (`T015`–`T023`).
4. **STOP and VALIDATE**: Run Scenario 1 in `quickstart.md` (register with 20 credits, style transfer, smart design advice, 9:16 / 1:1 / 3:4 exports, invalid file rejection).

### Incremental Delivery

1. **Setup + Foundational** → Core platform skeleton ready.
2. **+ US1 (P1)** → Core AI visual creation & export MVP ready.
3. **+ US2 (P2) & US3 (P2)** → Creative text workshop + WebSocket real-time collaborative whiteboard.
4. **+ US4 (P3) & US5 (P3)** → Inspiration Gallery community loop + credit recharge & idempotent payment.
5. **+ US6 (P4)** → Full Admin console + Prometheus/Grafana observability dashboards.
6. **+ Phase 9 (Polish)** → Automated integration/unit test verification & Constitution audit.

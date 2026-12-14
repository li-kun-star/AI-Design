# Implementation Plan: 统一 AI 创意共创工作台、多轮智能体与灵感画廊

**Branch**: `002-agent-collab-workspace` | **Date**: 2026-12-14 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/002-agent-collab-workspace/spec.md`, architectural baseline in existing Java 17 + Spring Boot 3.3.5 / MySQL 8.0 / Vue 3 stack, and AgentScope Java (`agentscope-java`) framework requirement for the ReAct Agent layer.

## Summary

Refactor the platform's fragmented single-turn Studio, Text Workshop, and standalone Whiteboard into a unified **AI Creative Workspace (`/workspace`)** while preserving and strengthening the site-wide **Inspiration Gallery (`/gallery`)**, **My Works (`/works`)**, **Recharge (`/recharge`)**, and **Admin Console (`/admin/*`)**.

Key technical pillars:
1. **AgentScope Java ReAct Engine**: Integrate `io.agentscope:agentscope-core:2.0.5` and `io.agentscope:agentscope-extensions-model-openai:2.0.5` (`ReActAgent`, `OpenAIChatModel`, `Toolkit` + `@Tool`, `ImageBlock` multimodal messages, Reactor `Flux<Event>` streaming, `Hook` token usage aggregation) wired to the configured multimodal DeepSeek-compatible endpoint.
2. **Three First-Class Agent Tools**: `list_style_templates` (live enabled styles), `generate_image` (upgraded `AiImageClient` supporting text-to-image, image-to-image, style transfer, and whiteboard sketch/annotation redraw with +2 credit deduction & automatic failure refund), and `publish_copy_version` (structured `STORY` / `COPYWRITING` artifact versioning).
3. **Unified Session & Real-Time Collaboration Hub**: Replace `/ws/whiteboard/{roomCode}` with `/ws/sessions/{sessionId}?token={jwt}` backed by persistent `creative_sessions`, `session_attachments`, `session_messages`, `session_artifacts` (`V3__agent_collab_workspace.sql`) and an in-memory `SessionRuntimeRegistry` providing seamless solo-to-collab upgrades (2–6 participants), `@AI` group-chat gating, bounded FIFO `@AI` queueing (max 3 pending), and real-time whiteboard stroke/background synchronization.
4. **Embedded Optional Whiteboard & Artifact Versioning**: Dual-tab right panel (`成品与版本` / `协作白板`) with one-click artifact-to-whiteboard background loading, auto-checked whiteboard multimodal snapshot attachment, preset image export (`9:16`, `1:1` avatar frame, `3:4`, `1:1`), and explicit per-user "save to my works" ownership feeding the moderated Inspiration Gallery light-social loop.
5. **Token-Based Integer Credit Billing & Observability**: Deduct `ceil(totalTokens / tokensPerCredit)` (default `1000`) + `2` credits per successful image tool invocation strictly from the triggering (`@AI`) user, record exact token usage in `ai_call_logs`, and surface token metrics on the Admin Dashboard. Fix `.gitignore` (`storage/` → `/storage/`) and ensure `com.aidesign.common.storage` is properly version-controlled.

## Technical Context

**Language/Version**: Java 17 LTS (Backend), TypeScript 5.6 + Vue 3.5 (Frontend)

**Primary Dependencies**:
- **Backend**: Spring Boot 3.3.5 (`spring-boot-starter-web`, `validation`, `security`, `data-jpa`, `websocket`, `actuator`), **AgentScope Java 2.0.5** (`io.agentscope:agentscope-core:2.0.5`, `io.agentscope:agentscope-extensions-model-openai:2.0.5`), Project Reactor (`reactor-core`, transitive with AgentScope), Flyway Core + Flyway MySQL, MySQL Connector/J, JJWT `0.12.6`
- **Frontend**: Vue 3.5, Vite 5.4, Vue Router 4.4, Pinia 2.2, Element Plus 2.8, ECharts 5.5, Axios 1.7

**Storage**:
- MySQL 8.0 (`utf8mb4_unicode_ci`) via Flyway migrations (`V1`–`V3`) for users, sessions, attachments, messages, artifacts, works, likes, comments, style templates, recharge packages/orders, and AI call/token logs
- Local filesystem (`app.storage.upload-dir`, default `./uploads`) via `StorageService` for uploaded reference images, whiteboard snapshots, and AI-generated PNGs
- In-memory `SessionRuntimeRegistry` (`ConcurrentHashMap`) for active WebSocket participant connections, whiteboard stroke sequences, and bounded FIFO `@AI` queues (max 3 pending)

**Testing**:
- Backend: JUnit 5 + Spring Boot Test (`MockMvc`, `StandardWebSocketClient`, H2 MySQL-mode / Testcontainers MySQL, mocked `ChatModel` / `AiImageClient` boundaries)
- Frontend: Vitest + Vue Test Utils + JSDOM (`vue-tsc && vite build`)

**Target Platform**: Linux server (JVM 17 + MySQL 8.0) and modern desktop/mobile web browsers (Chrome, Edge, Safari, Firefox)

**Project Type**: Full-stack Web Application (`backend/` modular monolith + `frontend/` Creator & Admin SPA)

**Performance Goals**:
- First streaming AI response chunk or tool-step card visible within 3 s for 95% of normal requests (`SC-002`)
- Real-time group chat, whiteboard stroke, and background sync end-to-end latency < 500 ms for 2–6 participants (`SC-003`)
- Admin Dashboard DAU, AI call, success rate, and token metrics 0% discrepancy vs `ai_call_logs` (`SC-007`)

**Constraints**:
- Strictly enforce upload boundary (`JPG`/`PNG`/`WEBP`, <= 10 MB), comment length (`1..300`), reject reason (`1..200`), title length (`1..100`), collaboration max participants (`2..6`), `@AI` pending queue cap (`3`), ReAct `maxIters` (`5`), and non-negative integer credits (`credits >= 0`)
- No Redis, STOMP, MinIO, WeChat Mini Program fields, or heavy social graph (followers/DMs) in MVP per Spec Assumptions & Constitution Principle II
- Clean removal of legacy single-turn `/api/ai/*` endpoints, standalone `/api/whiteboard/*` & `/ws/whiteboard/*`, and legacy frontend views (`StudioView`, `TextWorkshopView`, `WhiteboardView`)

**Scale/Scope**: Single-node modular monolith + Vue SPA; 13 MySQL tables (4 new, 1 evolved, 1 deprecated/dropped, 8 preserved), ~35 REST endpoints, 1 unified WebSocket endpoint (`/ws/sessions/{sessionId}`), 3 AgentScope `@Tool` methods

## Constitution Check

*GATE: Checked pre-design and re-verified post-design against [constitution.md](../../.specify/memory/constitution.md).*

| Principle / Gate | Pre-Design Check | Post-Design Verification |
|------------------|------------------|--------------------------|
| **I. 清晰的数据约束 (Clear Data Constraints)** | All new tables, REST DTOs, WebSocket frames, and Agent tool parameters must declare exact types, nullability, length bounds, and enums. | **PASS**: [data-model.md](./data-model.md) defines explicit MySQL column constraints (`CHECK`, `ENUM`, `UNIQUE`, FKs); [openapi.yaml](./contracts/openapi.yaml) and [workspace-ws.md](./contracts/workspace-ws.md) specify strict request/frame schemas; session-scoped `attachmentKey` prevents arbitrary file path passing by the LLM. |
| **II. 最小可用与不做额外扩展 (Minimal Viable & No Speculative Extensions)** | Only current `spec.md` scope; no unused generic `ext`/`metadata` columns, no full AgentScope all-in-one bloat, no Redis/STOMP/WeChat/followers. | **PASS**: Selected minimal `agentscope-core` + `agentscope-extensions-model-openai` dependencies only; dropped obsolete `whiteboard_rooms` table and legacy single-turn endpoints; omitted Redis, STOMP, followers, DMs, and WeChat fields; every new column in `V3__agent_collab_workspace.sql` maps directly to an `FR-*` entry. |
| **III. 不做过度防御性设计 (No Over-Defensive Design)** | Enforce validation strictly at external boundaries (HTTP controllers, WebSocket inbound frames, multipart uploads, external AI/payment adapters); fail fast internally without silent catches or redundant internal null checks. | **PASS**: All input validation occurs in DTO Bean Validation, `StorageService` upload boundary, and `WorkspaceWebSocketHandler` frame parser; internal services (`WorkspaceSessionService`, `CreativeAgentRunner`, `CreativeAgentToolkit`) trust validated domain objects and fail fast with explicit `DomainException` / `AGENT_RUN_FAILED` events. |

## Project Structure

### Documentation (this feature)

```text
specs/002-agent-collab-workspace/
├── spec.md                              # Feature specification (US1–US6, FR-001–FR-029, SC-001–SC-007)
├── plan.md                              # This file
├── research.md                          # Phase 0 architectural & AgentScope Java decisions
├── data-model.md                        # Phase 1 Flyway V3 schema, state machines & runtime state
├── quickstart.md                        # Phase 1 runnable validation & E2E scenarios
├── checklists/
│   └── requirements.md                  # Spec quality validation checklist (16/16 pass)
└── contracts/
    ├── openapi.yaml                     # REST API contract (Workspace, Artifacts, Gallery, Works, Payment, Admin)
    └── workspace-ws.md                  # Unified WebSocket JSON protocol contract
```

### Source Code (repository root)

```text
.gitignore                               # Fix `storage/` -> `/storage/` so Java common.storage package is tracked

backend/
├── pom.xml                              # Add io.agentscope:agentscope-core + agentscope-extensions-model-openai (2.0.5)
└── src/
    ├── main/
    │   ├── java/com/aidesign/
    │   │   ├── AiDesignApplication.java
    │   │   ├── common/
    │   │   │   ├── exception/           # ApiError, DomainException, GlobalExceptionHandler
    │   │   │   ├── security/            # JwtService, JwtAuthenticationFilter, SecurityConfig, SecurityUtils
    │   │   │   └── storage/             # StorageService (JPG/PNG/WEBP <=10MB validation & local store), FileController
    │   │   ├── auth/                    # Preserved creator & admin auth
    │   │   ├── user/                    # User, UserDailyActivity, UserCreditService (+ deductCreditsUpToAvailable)
    │   │   ├── style/                   # Preserved StyleTemplate & StyleController
    │   │   ├── work/                    # Work, WorkController, WorkService, WorkExportService (+ shared exportImageByUrl)
    │   │   ├── gallery/                 # Preserved GalleryController, GalleryService, WorkLike, WorkComment
    │   │   ├── payment/                 # Preserved RechargeController, RechargeService, PaymentCallbackController
    │   │   ├── admin/                   # Preserved Admin CRUD + evolved DashboardMetricsService/Dto (totalTokens)
    │   │   ├── ai/                      # Evolved AiCapability, AiCallLog (+tokens/sessionId), AiCallAuditService,
    │   │   │                            # AiImageClient (text-to-image + image-to-image/style/whiteboard redraw);
    │   │   │                            # REMOVED: legacy AiController, AiStudioService, AiTextCreativeService, AiTextClient
    │   │   └── workspace/               # NEW unified Workspace + AgentScope ReAct + Real-Time Collaboration module
    │   │       ├── CreativeSession.java / CreativeSessionRepository.java / SessionPreset.java / CollabStatus.java
    │   │       ├── SessionAttachment.java / SessionAttachmentRepository.java / AttachmentSourceType.java
    │   │       ├── SessionMessage.java / SessionMessageRepository.java / SenderType.java
    │   │       ├── SessionArtifact.java / SessionArtifactRepository.java / ArtifactType.java
    │   │       ├── WorkspaceController.java            # Sessions, collab enable/close/join, attachments, artifacts, export, save-work
    │   │       ├── WorkspaceSessionService.java        # Session CRUD, roomCode generation, artifact-to-work save, authz
    │   │       ├── SessionRuntimeRegistry.java         # Active WS peers, whiteboard strokes/bg, FIFO @AI queue (max 3)
    │   │       ├── WorkspaceWebSocketConfig.java       # Registers /ws/sessions/{sessionId}
    │   │       ├── WorkspaceWebSocketHandler.java      # Unified chat, @AI enqueue, whiteboard sync & streaming broadcast
    │   │       ├── agent/
    │   │       │   ├── AgentScopeConfig.java           # OpenAIChatModel builder (DeepSeek multimodal baseUrl + stream)
    │   │       │   ├── CreativeAgentPromptFactory.java # System prompts for GENERAL / IMAGE / COPYWRITING presets
    │   │       │   ├── CreativeAgentToolkit.java       # @Tool: list_style_templates, generate_image, publish_copy_version
    │   │       │   ├── TokenUsageTrackingHook.java     # AgentScope Hook capturing per-step tool events & ChatUsage tokens
    │   │       │   └── CreativeAgentOrchestrator.java  # Hydrates memory + ImageBlocks, runs ReActAgent.stream(), settles billing
    │   │       └── dto/                                # Strictly typed request/response & WS payload DTOs
    │   │   # REMOVED package: com.aidesign.whiteboard (replaced by com.aidesign.workspace)
    │   └── resources/
    │       ├── application.yml          # Add app.ai.billing.tokens-per-credit & image-tool-credits, max-iters
    │       ├── covers/                  # Preserved style cover SVGs
    │       ├── frames/                  # Preserved avatar frame PNGs
    │       └── db/migration/
    │           ├── V1__init_schema.sql
    │           ├── V2__seed_defaults.sql
    │           └── V3__agent_collab_workspace.sql      # New workspace tables, ai_call_logs token columns, drop whiteboard_rooms
    └── test/
        └── java/com/aidesign/
            ├── ai/                      # AiImageClientTest (text-to-image + image-to-image), TokenBillingIntegrationTest
            ├── workspace/               # WorkspaceSessionApiTest, CreativeAgentOrchestratorTest, WorkspaceWsCollabIntegrationTest
            ├── gallery/                 # Preserved GalleryModerationIntegrationTest
            ├── payment/                 # Preserved PaymentIdempotencyIntegrationTest
            └── admin/                   # Updated AdminApiIntegrationTest & AdminDashboardAccuracyIntegrationTest (+tokens)

frontend/
├── package.json
└── src/
    ├── router/index.ts                  # /workspace primary; redirect /studio, /text-workshop, /whiteboard -> /workspace
    ├── layouts/CreatorLayout.vue        # Simplified nav: 创意工作台 / 灵感画廊 / 我的作品 / 额度充值
    ├── api/
    │   ├── workspace.ts                 # NEW typed REST client for /api/sessions/* & artifacts
    │   ├── gallery.ts                   # Preserved gallery client
    │   ├── works.ts                     # Preserved my works client
    │   ├── recharge.ts                  # Preserved recharge client
    │   ├── admin.ts                     # Updated dashboard metrics typing (+totalTokens)
    │   └── studio.ts                    # Trimmed to fetchEnabledStyles() (or moved to styles.ts)
    │   # REMOVED: api/whiteboard.ts
    ├── composables/
    │   └── useWorkspaceSocket.ts        # NEW unified WS client (chat, streaming delta, tool steps, queue, whiteboard, credits)
    │   # REMOVED: composables/useWhiteboardSocket.ts
    ├── utils/
    │   ├── uploadValidation.ts          # Preserved JPG/PNG/WEBP <= 10MB check
    │   └── whiteboardReducer.ts         # Extended with backgroundUrl state & WB_* event types
    ├── components/
    │   ├── WhiteboardCanvas.vue         # Extended with background image rendering + composite PNG export
    │   ├── ExportModal.vue              # Extended to support exporting both workId and (sessionId, artifactId)
    │   ├── WorkCard.vue                 # Preserved gallery work card
    │   ├── WorkspaceChatPanel.vue       # NEW left chat stream, streaming bubble, collapsible tool steps, @AI autocomplete, whiteboard toggle
    │   ├── WorkspaceArtifactPanel.vue   # NEW right artifact viewer, v1/v2.. timeline, compare, load-to-whiteboard, save-to-works
    │   └── SessionSidebarDrawer.vue     # NEW collapsible history session list (create, switch, rename, delete)
    ├── views/
    │   ├── creator/
    │   │   ├── WorkspaceView.vue        # NEW unified AI Creative Workspace (solo + collab + dual-tab artifacts/whiteboard)
    │   │   ├── GalleryView.vue          # Preserved & enhanced with 「以此为灵感去创作」 jump to /workspace
    │   │   ├── MyWorksView.vue          # Preserved personal works & publish-to-gallery flow
    │   │   ├── RechargeView.vue         # Preserved recharge flow
    │   │   └── LoginView.vue            # Preserved login/register
    │   │   # REMOVED: StudioView.vue, TextWorkshopView.vue, WhiteboardView.vue
    │   └── admin/
    │       └── AdminDashboardView.vue   # Updated with new AiCapability labels & totalTokens KPI/column
    └── tests/
        ├── whiteboardReducer.test.ts    # Updated for backgroundUrl & WB_* actions
        ├── uploadValidation.test.ts     # Preserved
        ├── routerAuth.test.ts           # Updated for /workspace & legacy redirects
        └── workspaceStore.test.ts       # NEW unit tests for @AI mention, streaming accumulation & queue state
```

**Structure Decision**: Preserve the proven two-root modular monolith architecture (`backend/` + `frontend/`). Consolidate all new creative session, AgentScope ReAct orchestration, artifact versioning, and WebSocket collaboration logic into a cohesive `com.aidesign.workspace` backend module and modular Vue components under `frontend/src/views/creator/WorkspaceView.vue`, while keeping existing auth, style templates, works, Inspiration Gallery, recharge payments, and Admin Portal intact.

## Complexity Tracking

> No Constitution violations; table intentionally empty.

| Violation | Why Needed | Simpler Alternative Rejected Because |
|-----------|------------|-------------------------------------|
| — | — | — |

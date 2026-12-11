# Implementation Plan: AI-Design 智能创意设计与实时协作平台

**Branch**: `001-ai-creative-platform` | **Date**: 2026-12-11 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from [spec.md](./spec.md) and architecture constraints (Java 17 + Spring Boot, MySQL, Vue, WebSocket real-time collaboration, Prometheus + Grafana usage & monitoring panels).

## Summary

Deliver a full-stack web platform comprising a **Web Creator Portal** and a **Web Admin Management Console** backed by a modular **Java 17 + Spring Boot 3.3** backend and **MySQL 8.0** database. Creators can register/login (20 initial credits), perform composition-preserving AI image style transfer, request structured AI color/composition advice, generate creative stories/copywriting, export preset image formats (9:16 wallpaper, 1:1 avatar frame, 3:4 & 1:1 social media), collaborate in real time on a **WebSocket**-powered multi-user whiteboard (2–6 users), publish moderated works to an Inspiration Gallery with likes/comments, and recharge credits via a third-party payment flow. Administrators manage users, moderate works, maintain style templates, inspect orders, and monitor DAU and AI call volume/success rates via both an exact transactional **Admin Dashboard** and **Prometheus + Grafana** metrics/dashboards.

## Technical Context

**Language/Version**: Java 17 LTS (Backend), TypeScript 5.x + Vue 3 (Frontend)
**Primary Dependencies**:
- Backend: Spring Boot 3.3.x (Web, Validation, Security, Data JPA, WebSocket, Actuator), Flyway, JJWT, Micrometer Prometheus Registry, MySQL Connector/J
- Frontend: Vue 3, Vite, Vue Router, Pinia, Element Plus, ECharts, Axios
- Observability: Prometheus + Grafana (scraping `/actuator/prometheus`)
**Storage**: MySQL 8.0 (`utf8mb4_unicode_ci`) for relational data; local filesystem directory (`storage.upload-dir`) for uploaded/generated/exported PNG/JPG/WEBP assets; in-memory `ConcurrentHashMap` for active WebSocket whiteboard stroke state
**Testing**: JUnit 5 + Spring Boot Test (`MockMvc`, WebSocket test client, `@MockitoBean` / `MockRestServiceServer` for external AI/payment boundaries, Testcontainers MySQL or H2 MySQL-mode for integration tests); Vitest + Vue Test Utils for frontend unit/component tests
**Target Platform**: Linux server (Docker Compose / native JVM + Node build) and modern desktop/mobile web browsers (Chrome, Edge, Safari, Firefox)
**Project Type**: Web application (Spring Boot backend + Vue 3 SPA frontend + Prometheus/Grafana monitoring stack)
**Performance Goals**:
- Whiteboard stroke broadcast end-to-end latency < 500 ms for 2–6 concurrent users (`SC-004`)
- Text creative generation <= 10 s for 95% of normal requests (`SC-003`)
- Payment callback credit settlement visible within 5 s with 100% idempotency (`SC-005`)
- Admin dashboard metrics 0% discrepancy vs `ai_call_logs` (`SC-007`)
**Constraints**:
- Strict boundary validation on uploads (`JPG`/`PNG`/`WEBP`, <= 10 MB), keywords, comments (1–300 chars), and reject reasons (1–200 chars)
- Atomic credit deduction before external AI calls with guaranteed refund on AI failure/timeout
- No WeChat Mini Program fields/endpoints in this phase (deferred per Spec Assumptions & Constitution Principle II)
- No Redis or unrequested distributed middleware in MVP
**Scale/Scope**: Single-node modular monolith + Vue SPA + Prometheus/Grafana; 10 MySQL tables, ~28 REST endpoints, 1 WebSocket endpoint (`/ws/whiteboard/{roomCode}`), 8 Micrometer metric families

## Constitution Check

*GATE: Checked pre-design and re-verified post-design against [constitution.md](../../.specify/memory/constitution.md).*

| Principle / Gate | Pre-Design Check | Post-Design Verification |
|------------------|------------------|--------------------------|
| **I. 清晰的数据约束 (Clear Data Constraints)** | All inputs, outputs, and persisted entities must declare exact types, nullability, lengths, and enums. | **PASS**: [data-model.md](./data-model.md) defines explicit MySQL column types, constraints, and state machines; [openapi.yaml](./contracts/openapi.yaml) and [whiteboard-ws.md](./contracts/whiteboard-ws.md) enforce strict DTO schemas and Bean Validation bounds. |
| **II. 最小可用与不做额外扩展 (Minimal Viable)** | Only current MVP scope; zero speculative fields (`ext`, `metadata`, `reserved`), no WeChat fields, no unused RBAC/Redis/microservices. | **PASS**: Omitted Redis, MinIO, STOMP, multi-role RBAC, coupons, and WeChat fields. Only `user_daily_activity` was added beyond basic user timestamps because `FR-023` + `SC-007` explicitly require exact multi-day DAU trend history. |
| **III. 不做过度防御性设计 (No Over-Defensive Design)** | Validate strictly at external boundaries (HTTP controllers, WebSocket inbound frames, payment/AI adapters); fail fast internally with zero silent catches or redundant null checks. | **PASS**: Validation concentrated at DTO/WebSocket/file-upload boundaries and global `@RestControllerAdvice`. Internal services trust validated commands; AI errors immediately refund credits, log `FAILED`, and return explicit HTTP errors. |

## Project Structure

### Documentation (this feature)

```text
specs/001-ai-creative-platform/
├── spec.md                              # Feature specification
├── plan.md                              # This file
├── research.md                          # Phase 0 architectural decisions
├── data-model.md                        # Phase 1 MySQL schema & state machines
├── quickstart.md                        # Phase 1 runnable validation scenarios
└── contracts/
    ├── openapi.yaml                     # REST API contract (Creator, Payment, Admin)
    ├── whiteboard-ws.md                 # WebSocket JSON protocol contract
    └── prometheus-metrics.md            # Prometheus & Grafana metrics contract
```

### Source Code (repository root)

```text
backend/
├── pom.xml
└── src/
    ├── main/
    │   ├── java/com/aidesign/
    │   │   ├── AiDesignApplication.java
    │   │   ├── common/                  # ApiError, GlobalExceptionHandler, SecurityConfig, JwtService, StorageService
    │   │   ├── auth/                    # Creator & Admin auth controllers/services/DTOs
    │   │   ├── user/                    # User entity, UserDailyActivity, credit atomic ops
    │   │   ├── style/                   # StyleTemplate entity, public & admin CRUD
    │   │   ├── work/                    # Work entity, preset image export (Graphics2D), personal works
    │   │   ├── ai/                      # AiCallLog, AiTextClient, AiImageClient, AiOrchestrationService
    │   │   ├── whiteboard/              # WhiteboardRoom, WebSocketConfig, WhiteboardWsHandler, RoomRuntimeRegistry
    │   │   ├── gallery/                 # Public gallery queries, WorkLike, WorkComment
    │   │   ├── payment/                 # RechargePackage, RechargeOrder, PaymentGateway, idempotent callback
    │   │   └── admin/                   # Admin user/work moderation, order queries, DashboardMetricsService
    │   └── resources/
    │       ├── application.yml
    │       ├── frames/                  # Built-in PNG avatar frame overlays (CLASSIC_GOLD, NEON_GLOW, MINIMAL_WHITE)
    │       └── db/migration/
    │           ├── V1__init_schema.sql
    │           └── V2__seed_defaults.sql
    └── test/
        └── java/com/aidesign/
            ├── auth/
            ├── ai/
            ├── work/
            ├── whiteboard/
            ├── gallery/
            ├── payment/
            └── admin/

frontend/
├── package.json
├── vite.config.ts
├── tsconfig.json
└── src/
    ├── main.ts
    ├── router/                          # Creator routes + /admin/* routes with isolated guards
    ├── stores/                          # creatorAuth.ts, adminAuth.ts
    ├── api/                             # Typed Axios client & domain API modules matching openapi.yaml
    ├── types/                           # Shared TypeScript interfaces derived from contracts
    ├── layouts/                         # CreatorLayout.vue, AdminLayout.vue
    ├── views/
    │   ├── creator/                     # Login, Studio (Style Transfer + Design Advice), TextWorkshop, Whiteboard, Gallery, MyWorks, Recharge
    │   └── admin/                       # AdminLogin, Dashboard (ECharts + Grafana link), Users, WorksReview, Styles, Orders
    └── components/                      # WhiteboardCanvas.vue, WorkCard.vue, ExportModal.vue
└── tests/

monitoring/
├── docker-compose.yml                   # MySQL 8.0, Prometheus, Grafana (local stack)
├── prometheus/
│   └── prometheus.yml                   # Scrapes backend /actuator/prometheus
└── grafana/
    ├── provisioning/
    │   ├── datasources/prometheus.yml
    │   └── dashboards/dashboards.yml
    └── dashboards/
        └── ai-design-overview.json      # DAU, AI calls by capability, success rate, P95 latency, credits
```

**Structure Decision**: Two main application roots (`backend/` for Java 17 Spring Boot modular monolith, `frontend/` for unified Vue 3 Creator + Admin SPA) plus `monitoring/` for Prometheus + Grafana configuration. This aligns directly with the required technology stack while minimizing cross-repo duplication and operational overhead.

## Complexity Tracking

> No Constitution violations; table intentionally empty.

| Violation | Why Needed | Simpler Alternative Rejected Because |
|-----------|------------|-------------------------------------|
| — | — | — |

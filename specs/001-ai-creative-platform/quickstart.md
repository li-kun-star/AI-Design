# Quickstart & Validation Guide: AI-Design 智能创意设计与实时协作平台

**Feature**: `001-ai-creative-platform` | **Plan**: [plan.md](./plan.md)

This guide defines the prerequisites, startup commands, and end-to-end validation scenarios proving all core flows work once implemented.

## 1. Prerequisites

- **JDK 17** & **Maven 3.9+**
- **Node.js 20+** & **npm**
- **Docker & Docker Compose** (for MySQL 8.0, Prometheus, and Grafana)
- External AI API key (e.g., OpenAI-compatible text endpoint and image style-transfer endpoint) exported as environment variables:
  - `MYSQL_HOST=127.0.0.1`, `MYSQL_PORT=3306`, `MYSQL_DATABASE=ai_design`, `MYSQL_USER=...`, `MYSQL_PASSWORD=...`
  - `JWT_SECRET=<at-least-32-char-secret>`
  - `AI_TEXT_BASE_URL`, `AI_TEXT_API_KEY`, `AI_TEXT_MODEL`
  - `AI_IMAGE_BASE_URL`, `AI_IMAGE_API_KEY`
  - `PAYMENT_MODE=sandbox` (or live third-party gateway credentials)
  - `ADMIN_INIT_USERNAME=admin`, `ADMIN_INIT_PASSWORD=<initial-admin-password>`

## 2. Start Infrastructure & Applications

```bash
# 1. Start MySQL, Prometheus, and Grafana
docker compose -f monitoring/docker-compose.yml up -d

# 2. Run backend tests and start Spring Boot (runs Flyway migrations automatically)
cd backend
mvn test
mvn spring-boot:run

# 3. Run frontend tests and start Vue dev server (in a separate terminal)
cd frontend
npm install
npm test
npm run dev
```

Access endpoints:
- **Creator Web Portal**: `http://localhost:5173/`
- **Admin Web Console**: `http://localhost:5173/admin/login`
- **Backend API & Prometheus Metrics**: `http://localhost:8080/api/...` and `http://localhost:8080/actuator/prometheus`
- **Prometheus UI**: `http://localhost:9090`
- **Grafana Dashboard**: `http://localhost:3000` (`AI-Design Platform Overview`)

---

## 3. End-to-End Validation Scenarios

### Scenario 1: Creator Registration, Style Transfer, Smart Advice & Preset Export (US1)
1. Register a new creator account via Creator Portal (`POST /api/auth/register`) and verify initial balance is `20` credits.
2. Upload a compliant PNG/JPG/WEBP image (<= 10 MB) and select an enabled style template (`POST /api/ai/style-transfer`). Verify balance drops by `2` credits (`18` remaining), composition is preserved, and the work appears in `My Works` (`GET /api/works/mine`).
3. Request smart design advice (`POST /api/ai/design-advice`) on the work. Verify 3–5 hex colors with roles (`PRIMARY`/`SECONDARY`/`ACCENT`), <= 3 composition tips, and balance drops by `1` credit (`17` remaining).
4. Export presets (`POST /api/works/{id}/export`) for `WALLPAPER_9_16`, `AVATAR_FRAME_1_1` (`CLASSIC_GOLD`), and `SOCIAL_3_4` / `SOCIAL_1_1`. Verify valid PNG binaries with exact target aspect ratios.
5. Attempt uploading an invalid file (e.g., `.txt` or > 10 MB) and verify immediate `400` rejection with zero credit deduction.

### Scenario 2: AI Text Creative Workshop (US2)
1. In Text Workshop, choose `STORY` or `COPYWRITING`, enter 1–5 keywords, and submit (`POST /api/ai/text-creative`).
2. Verify Chinese creative output matches keywords, balance drops by `1` credit, and saving (`POST /api/works/text`) persists the work in `My Works`.

### Scenario 3: Real-Time WebSocket Collaborative Whiteboard (US3)
1. Creator A creates a whiteboard room (`POST /api/whiteboard/rooms`) and connects via WebSocket (`ws://localhost:8080/ws/whiteboard/{roomCode}?token=...`, see [whiteboard-ws.md](./contracts/whiteboard-ws.md)).
2. Creator B joins the same `roomCode` in a second browser session.
3. Creator A sends `STROKE_DRAW`; Creator B receives `STROKE_COMMITTED` within 500 ms. Creator B sends `STROKE_UNDO`; both canvases converge cleanly.
4. Reconnect Creator B and verify `STATE_SYNC` restores the active stroke sequence.
5. Save snapshot (`POST /api/whiteboard/rooms/{roomCode}/snapshot`) and verify the resulting `WHITEBOARD_IMAGE` work appears in `My Works`.

### Scenario 4: Moderation & Inspiration Gallery Interaction (US4 & US6)
1. Creator A submits a work for publication (`POST /api/works/{id}/publish`) → status becomes `PENDING` (not visible in `GET /api/gallery/works`).
2. Admin logs in (`POST /api/admin/auth/login`), views pending works (`GET /api/admin/works?reviewStatus=PENDING`), and approves (`POST /api/admin/works/{id}/review`).
3. Creator B views the work in Inspiration Gallery (`GET /api/gallery/works`), toggles like (`POST /api/gallery/works/{id}/like`), and posts a comment (`POST /api/gallery/works/{id}/comments`). Verify counts update accurately without duplicate likes.

### Scenario 5: Credit Recharge & Idempotent Callback (US5)
1. Creator selects a package and creates an order (`POST /api/recharge/orders`).
2. Trigger sandbox payment completion callback (`POST /api/payments/callback`) twice with the same `orderNo` and `tradeNo`.
3. Verify order status transitions `PENDING -> PAID`, user credits increase **exactly once**, and the order is visible in both `GET /api/recharge/orders` and `GET /api/admin/orders`.

### Scenario 6: Admin Governance, Dashboard Accuracy & Prometheus/Grafana Monitoring (US6)
1. Admin disables a style template (`PUT /api/admin/styles/{id}`) → verify Creator Studio no longer returns it (`GET /api/styles`) and rejects stale submissions.
2. Admin disables a creator account (`PATCH /api/admin/users/{id}/status`) → verify subsequent AI/whiteboard/publish/comment calls from that user are rejected.
3. Query `GET /api/admin/dashboard/metrics?range=today` (and `7d`, `30d`) and cross-check totals/success rates against `ai_call_logs` in MySQL (0% discrepancy).
4. Open `http://localhost:8080/actuator/prometheus` and Grafana (`http://localhost:3000`) to confirm live AI call counters, capability breakdowns, success rates, latency histograms, and DAU panels populate as expected (see [prometheus-metrics.md](./contracts/prometheus-metrics.md)).

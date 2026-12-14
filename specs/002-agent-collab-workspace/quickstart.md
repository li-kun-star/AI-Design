# Quickstart Validation Guide: 统一 AI 创意共创工作台、多轮智能体与灵感画廊

**Feature**: `002-agent-collab-workspace` | **Date**: 2026-12-14

This guide documents runnable validation steps to verify all 6 User Stories (`US1`–`US6`) and 7 Success Criteria (`SC-001`–`SC-007`) against [spec.md](./spec.md), [data-model.md](./data-model.md), [openapi.yaml](./contracts/openapi.yaml), and [workspace-ws.md](./contracts/workspace-ws.md).

---

## 1. Prerequisites & Configuration

- **Runtime**: JDK 17+, Maven 3.9+, Node.js 20+, MySQL 8.0 (or Docker Compose via `monitoring/docker-compose.yml`).
- **Environment Variables** (copy `.env.example` to `.env` and fill real keys for live E2E):
  - `AI_TEXT_BASE_URL` / `AI_TEXT_API_KEY` / `AI_TEXT_MODEL` (multimodal DeepSeek-compatible endpoint, e.g. DeepSeek Flash)
  - `AI_IMAGE_PROTOCOL` (`OPENAI` | `GEMINI` | `CUSTOM`) / `AI_IMAGE_BASE_URL` / `AI_IMAGE_API_KEY` / `AI_IMAGE_MODEL` (e.g. `qwen-image-3.0`)
  - `AI_BILLING_TOKENS_PER_CREDIT=1000` (optional override; default `1000`)
  - `AI_BILLING_IMAGE_TOOL_CREDITS=2` (optional override; default `2`)

---

## 2. Automated Test Suite Verification

Run backend and frontend automated tests (external AI providers are mocked at boundary in integration tests):

```bash
# Backend compilation + Flyway V1-V3 migration + Unit & Integration Tests
cd backend && mvn test

# Frontend TypeScript check + Unit Tests + Production Build
cd frontend && npm test && npm run build
```

**Expected Outcomes**:
- All backend tests pass, including:
  - AgentScope `ReActAgent` multi-turn tool orchestration (`list_style_templates`, `generate_image`, `publish_copy_version`) and max-iteration guard (`FR-007`–`FR-010`)
  - Unified WebSocket solo & multiplayer group chat, `@AI` gating, 3-item FIFO queue cap (`QUEUE_FULL` on 4th), whiteboard sync + background sync, and owner-only collab close (`FR-011`–`FR-018`)
  - Token-to-credit rounding (`ceil(totalTokens / 1000)`), image tool +2 credit deduction & failure refund, multiplayer `@AI` payer attribution (`FR-027`)
  - Artifact save-to-work ownership, preset export (`9:16`, `1:1` frame, `3:4`, `1:1`), gallery moderation (`APPROVED`-only), likes/comments, payment idempotency, and admin dashboard exact token & call accuracy (`SC-005`–`SC-007`)
- Frontend Vitest suite and `vue-tsc && vite build` exit with code `0`.

---

## 3. Local Startup

```bash
# 1. Start MySQL 8.0
docker compose -f monitoring/docker-compose.yml up -d

# 2. Start Spring Boot backend (port 8080, runs Flyway V1..V3 automatically)
cd backend && mvn spring-boot:run

# 3. Start Vue 3 frontend dev server (port 5173)
cd frontend && npm run dev
```

---

## 4. End-to-End Manual Validation Scenarios

### Scenario A — Unified Workspace & Multi-Turn ReAct Agent (`US1`, `US4`, `SC-001`, `SC-002`)
1. Register Creator A (`/login`) and verify initial balance is `20` credits and landing page is `/workspace`.
2. Navigate to legacy URLs `/studio`, `/text-workshop`, `/whiteboard` and confirm automatic redirect to `/workspace`.
3. Send a brainstorming message (no image request yet) → verify typewriter streaming response within 3 s and **no** premature artifact created on the right panel.
4. Upload a JPG/PNG reference image (verify >10 MB or unsupported MIME is rejected before sending) and ask the Agent to generate a styled poster using an enabled platform style → verify collapsible tool step cards (`list_style_templates` / `generate_image`) appear above the reply and right panel displays `v1` image artifact.
5. Ask the Agent to write matching social media copy → verify right panel adds `v2` text artifact (`COPYWRITING`), switch between `v1` and `v2`, test `v1` preset export (`9:16` / `1:1` avatar frame), and refresh the browser to verify full persistence.

### Scenario B — Seamless Collaboration, `@AI` Gating & 3-Item FIFO Queue (`US2`, `SC-003`)
1. In Creator A's existing session, click **「开启协作」** (max participants `6`) → verify 8-char room code & invite link are generated with all prior messages and `v1`/`v2` intact.
2. Open an incognito window, register Creator B, and join via the room code/invite link.
3. Creator B sends a plain message (without `@AI`) → verify real-time broadcast to Creator A, **no** Agent trigger, and **0** credits deducted.
4. Trigger 4 rapid `@AI` messages while the first is running → verify messages 1–3 queue with live queue indicator (`排队 1/3..3/3`) and execute sequentially in FIFO order, while the 4th returns `QUEUE_FULL` without blocking plain chat.
5. Verify Creator B cannot close collaboration; Creator A clicks **「关闭协作」** → Creator B receives `COLLAB_CLOSED` and disconnects, while Creator A remains in solo mode with full history preserved.

### Scenario C — Embedded Whiteboard & Multimodal Context (`US3`, `SC-004`)
1. On right-panel image `v1`, click **「载入到白板修改」** → verify right panel switches to「协作白板」with `v1` loaded as background (synced to peers if in collab mode).
2. Circle a region on the canvas with red brush → verify left input's **「附带当前白板」** checkbox auto-checks.
3. Send an edit instruction (or `@AI` in collab mode) → verify Agent acknowledges the circled area and generates `v3` incorporating the modification.

### Scenario D — Save to Works, Inspiration Gallery Light Social & Moderation (`US4`, `US5`, `SC-005`)
1. Verify `v1`–`v3` have **not** auto-polluted「我的作品」. Creator A clicks **「保存到我的作品」** on `v3` and submits it for gallery review (`PENDING`).
2. Confirm `/gallery` (logged out) does **not** display the pending work.
3. Log in to `/admin/login`, approve the work in「作品审核」→ verify it immediately appears in `/gallery` under `全部作品` and `图像作品`.
4. Creator B visits `/gallery`, filters/sorts, toggles like twice (verify count `0 -> 1 -> 0 -> 1` and idempotency), posts a comment (1–300 chars), and clicks **「以此为灵感去创作」** to jump to `/workspace`.

### Scenario E — Token Billing, Recharge & Admin Dashboard (`US6`, `SC-006`, `SC-007`)
1. Verify each completed Agent turn deducted `ceil(totalTokens / 1000)` credits + `2` credits per successful `generate_image` call strictly from the `@AI` trigger user.
2. Complete a sandbox recharge order on `/recharge`, replay the callback payload, and verify credits increment once.
3. Open `/admin/dashboard` across `today` / `7d` / `30d` and verify DAU, new works, AI call totals, success rate, and total token metrics match `ai_call_logs` with 0% discrepancy.

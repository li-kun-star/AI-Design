---

description: "Actionable, dependency-ordered task list for 统一 AI 创意共创工作台、多轮智能体与灵感画廊"
---

# Tasks: 统一 AI 创意共创工作台、多轮智能体与灵感画廊

**Input**: Design documents from `/specs/002-agent-collab-workspace/`

**Prerequisites**: `plan.md`, `spec.md`, `research.md`, `data-model.md`, `contracts/openapi.yaml`, `contracts/workspace-ws.md`, `quickstart.md`

**Tests**: Core backend integration/unit tests and frontend Vitest updates are included in Phase 9 to replace deleted legacy test suites (`AiBillingIntegrationTest`, `WhiteboardWsIntegrationTest`) and satisfy `quickstart.md` verification.

**Organization**: Tasks are grouped by user story (`US1`–`US6`) to enable independent implementation and incremental delivery.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: User story mapping (`[US1]`–`[US6]`); omitted for Setup, Foundational, and Polish phases
- Exact repository-relative file paths are included in every task

## Path Conventions

- **Backend**: `backend/src/main/java/com/aidesign/...`, `backend/src/main/resources/...`, `backend/src/test/java/com/aidesign/...`
- **Frontend**: `frontend/src/...`, `frontend/tests/...`

---

## Phase 1: Setup (Shared Infrastructure & Legacy Cleanup)

**Purpose**: Fix repository ignore defect, add AgentScope Java dependencies and configuration, and remove obsolete single-turn AI and standalone whiteboard modules.

- [X] T001 Fix root `.gitignore` (`storage/` → `/storage/`) so `backend/src/main/java/com/aidesign/common/storage/` is tracked cleanly in git worktrees
- [X] T002 Add AgentScope Java 2.0.5 dependencies (`io.agentscope:agentscope-core:2.0.5` and `io.agentscope:agentscope-extensions-model-openai:2.0.5`) in `backend/pom.xml`
- [X] T003 [P] Add AgentScope and token billing properties (`app.ai.billing.tokens-per-credit`, `app.ai.billing.image-tool-credits`, `app.ai.agent.max-iters`, `app.ai.agent.history-window`) in `backend/src/main/resources/application.yml` and `.env.example`
- [X] T004 [P] Remove legacy single-turn AI and standalone whiteboard classes (`backend/src/main/java/com/aidesign/ai/AiController.java`, `AiStudioService.java`, `AiTextCreativeService.java`, `AiTextClient.java`, `backend/src/main/java/com/aidesign/ai/dto/*`, `backend/src/main/java/com/aidesign/whiteboard/*`) and legacy frontend files (`frontend/src/views/creator/StudioView.vue`, `TextWorkshopView.vue`, `WhiteboardView.vue`, `frontend/src/api/whiteboard.ts`, `frontend/src/composables/useWhiteboardSocket.ts`)

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Core storage, database migration (`V3`), entities, repositories, upgraded image client, AgentScope model config, and shared runtime registry required before any user story can run.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

- [X] T005 Implement local asset storage boundary validation (JPG/PNG/WEBP, <= 10 MB) and static file serving in `backend/src/main/java/com/aidesign/common/storage/StorageService.java` and `backend/src/main/java/com/aidesign/common/storage/FileController.java`
- [X] T006 Create Flyway migration `backend/src/main/resources/db/migration/V3__agent_collab_workspace.sql` creating `creative_sessions`, `session_attachments`, `session_messages`, `session_artifacts`, evolving `ai_call_logs`, and dropping `whiteboard_rooms` per `specs/002-agent-collab-workspace/data-model.md` (`CreativeSession.*`, `SessionAttachment.*`, `SessionMessage.*`, `SessionArtifact.*`, `AiCallLog.capability`, `AiCallLog.session_id`, `AiCallLog.prompt_tokens`, `AiCallLog.completion_tokens`, `AiCallLog.total_tokens`)
- [X] T007 [P] Create `CreativeSession` entity, enums (`SessionPreset`, `CollabStatus`), and `CreativeSessionRepository` in `backend/src/main/java/com/aidesign/workspace/CreativeSession.java`, `SessionPreset.java`, `CollabStatus.java`, and `CreativeSessionRepository.java` enforcing canonical constraints in `specs/002-agent-collab-workspace/data-model.md` for `CreativeSession.id`, `CreativeSession.owner_user_id`, `CreativeSession.title`, `CreativeSession.preset`, `CreativeSession.collab_enabled`, `CreativeSession.room_code`, `CreativeSession.max_participants`, `CreativeSession.collab_status`, `CreativeSession.whiteboard_bg_url`, `CreativeSession.next_artifact_version`, `CreativeSession.last_activity_at`, `CreativeSession.created_at`, `CreativeSession.updated_at`
- [X] T008 [P] Create `SessionAttachment` entity, `AttachmentSourceType` enum, and `SessionAttachmentRepository` in `backend/src/main/java/com/aidesign/workspace/SessionAttachment.java`, `AttachmentSourceType.java`, and `SessionAttachmentRepository.java` enforcing canonical constraints in `specs/002-agent-collab-workspace/data-model.md` for `SessionAttachment.id`, `SessionAttachment.session_id`, `SessionAttachment.attachment_key`, `SessionAttachment.source_type`, `SessionAttachment.file_url`, `SessionAttachment.mime_type`, `SessionAttachment.uploaded_by_user_id`, `SessionAttachment.created_at`
- [X] T009 [P] Create `SessionMessage` entity, `SenderType` enum, and `SessionMessageRepository` in `backend/src/main/java/com/aidesign/workspace/SessionMessage.java`, `SenderType.java`, and `SessionMessageRepository.java` enforcing canonical constraints in `specs/002-agent-collab-workspace/data-model.md` for `SessionMessage.id`, `SessionMessage.session_id`, `SessionMessage.sender_type`, `SessionMessage.sender_user_id`, `SessionMessage.content`, `SessionMessage.mention_ai`, `SessionMessage.attachments_json`, `SessionMessage.tool_steps_json`, `SessionMessage.prompt_tokens`, `SessionMessage.completion_tokens`, `SessionMessage.total_tokens`, `SessionMessage.credits_charged`, `SessionMessage.created_at`
- [X] T010 [P] Create `SessionArtifact` entity, `ArtifactType` enum, and `SessionArtifactRepository` in `backend/src/main/java/com/aidesign/workspace/SessionArtifact.java`, `ArtifactType.java`, and `SessionArtifactRepository.java` enforcing canonical constraints in `specs/002-agent-collab-workspace/data-model.md` for `SessionArtifact.id`, `SessionArtifact.session_id`, `SessionArtifact.version_no`, `SessionArtifact.artifact_type`, `SessionArtifact.title`, `SessionArtifact.image_url`, `SessionArtifact.source_image_url`, `SessionArtifact.style_template_id`, `SessionArtifact.text_category`, `SessionArtifact.text_content`, `SessionArtifact.keywords`, `SessionArtifact.created_by_user_id`, `SessionArtifact.source_message_id`, `SessionArtifact.created_at`, `SessionArtifact.updated_at`
- [X] T011 [P] Evolve `AiCapability`, `AiCallLog`, and `AiCallAuditService` in `backend/src/main/java/com/aidesign/ai/AiCapability.java`, `AiCallLog.java`, and `AiCallAuditService.java` to support canonical definitions in `specs/002-agent-collab-workspace/data-model.md` for `AiCallLog.capability`, `AiCallLog.session_id`, `AiCallLog.prompt_tokens`, `AiCallLog.completion_tokens`, `AiCallLog.total_tokens`
- [X] T012 [P] Add non-negative atomic credit settlement method `deductCreditsUpToAvailable` in `backend/src/main/java/com/aidesign/user/UserCreditService.java` and `UserRepository.java` respecting `User.credits` in `specs/002-agent-collab-workspace/data-model.md`
- [X] T013 [P] Upgrade `AiImageClient` in `backend/src/main/java/com/aidesign/ai/AiImageClient.java` with `generateImage(prompt, referenceImageBytes, referenceExtension, aspectRatio)` supporting both text-to-image (nullable reference) and image-to-image/style/whiteboard redraw across `OPENAI`, `GEMINI`, and `CUSTOM` protocols
- [X] T014 Create AgentScope `OpenAIChatModel` configuration in `backend/src/main/java/com/aidesign/workspace/agent/AgentScopeConfig.java` and unified WebSocket endpoint registration (`/ws/sessions/{sessionId}`) in `backend/src/main/java/com/aidesign/workspace/WorkspaceWebSocketConfig.java` and `backend/src/main/java/com/aidesign/workspace/SessionRuntimeRegistry.java` (depends on T002, T003, T007)

**Checkpoint**: Foundation ready — user story implementation can now begin.

---

## Phase 3: User Story 1 - 统一 AI 创意工作台与多轮多模态智能体共创 (Priority: P1) 🎯 MVP

**Goal**: Deliver the unified `/workspace` experience with persistent solo sessions, AgentScope Java multimodal ReAct Agent (`list_style_templates`, `generate_image`, `publish_copy_version`), typewriter streaming + collapsible tool step cards, and navigation refactor with legacy route redirects.

**Independent Test**: Log in as a creator, enter `/workspace`, verify `/studio` / `/text-workshop` / `/whiteboard` redirect to `/workspace`, conduct a multi-turn brainstorming chat (no right-panel pollution), upload a reference image + pick an enabled style to generate `v1` image artifact via AgentScope tool calling, ask for matching social copy to generate `v2` text artifact, and reload the browser to confirm full history persistence.

### Implementation for User Story 1

- [X] T015 [P] [US1] Create workspace REST & WebSocket DTOs (`CreativeSessionSummary`, `CreativeSessionDetail`, `SessionMessageDto`, `SessionArtifactDto`, `SessionAttachmentDto`, `ToolStepDto`, `CreateSessionRequest`, `UpdateSessionRequest`) in `backend/src/main/java/com/aidesign/workspace/dto/` matching `specs/002-agent-collab-workspace/contracts/openapi.yaml` and enforcing `CreativeSession.title`, `CreativeSession.preset`, `SessionMessage.content` in `specs/002-agent-collab-workspace/data-model.md`
- [X] T016 [P] [US1] Implement preset-aware system prompt builder (`GENERAL`, `IMAGE`, `COPYWRITING`) in `backend/src/main/java/com/aidesign/workspace/agent/CreativeAgentPromptFactory.java` referencing `CreativeSession.preset` in `specs/002-agent-collab-workspace/data-model.md`
- [X] T017 [P] [US1] Implement AgentScope `@Tool` methods (`list_style_templates`, `generate_image`, `publish_copy_version`) in `backend/src/main/java/com/aidesign/workspace/agent/CreativeAgentToolkit.java` creating versioned `SessionArtifact` records per `SessionArtifact.version_no`, `SessionArtifact.artifact_type`, `SessionArtifact.title`, `SessionArtifact.image_url`, `SessionArtifact.source_image_url`, `SessionArtifact.style_template_id`, `SessionArtifact.text_category`, `SessionArtifact.text_content`, `SessionArtifact.keywords`, `SessionArtifact.created_by_user_id` in `specs/002-agent-collab-workspace/data-model.md`
- [X] T018 [P] [US1] Implement AgentScope `Hook` for step-level tool callbacks and `ChatUsage` accumulation in `backend/src/main/java/com/aidesign/workspace/agent/TokenUsageTrackingHook.java`
- [X] T019 [US1] Implement `CreativeAgentOrchestrator` in `backend/src/main/java/com/aidesign/workspace/agent/CreativeAgentOrchestrator.java` to hydrate recent `SessionMessage` history into `InMemoryMemory`, attach `ImageBlock` (`Base64Source`) from `SessionAttachment`, execute `ReActAgent.stream(..., StreamOptions)` with `maxIters(5)`, persist assistant `SessionMessage` (`tool_steps_json`, token fields), and emit streaming/artifact callbacks (depends on T014, T016, T017, T018)
- [X] T020 [US1] Implement solo session CRUD, session detail hydration, and multipart attachment upload (`img_N` / `wb_N` registration validating `SessionAttachment.source_type`, `SessionAttachment.mime_type`, `SessionAttachment.attachment_key` in `specs/002-agent-collab-workspace/data-model.md`) in `backend/src/main/java/com/aidesign/workspace/WorkspaceSessionService.java` (depends on T005, T007, T008, T009, T010)
- [X] T021 [US1] Implement session CRUD and attachment upload endpoints (`GET/POST /api/sessions`, `GET/PATCH/DELETE /api/sessions/{sessionId}`, `POST /api/sessions/{sessionId}/attachments`) in `backend/src/main/java/com/aidesign/workspace/WorkspaceController.java` per `specs/002-agent-collab-workspace/contracts/openapi.yaml` (depends on T015, T020)
- [X] T022 [US1] Implement solo WebSocket handshake (`User.status` check per `specs/002-agent-collab-workspace/data-model.md`), `SESSION_STATE_SYNC`, `CHAT_SEND`, `CHAT_MESSAGE_CREATED`, `AGENT_RUN_STARTED`, `AGENT_TOOL_START`, `AGENT_TOOL_RESULT`, `AGENT_TEXT_DELTA`, `ARTIFACT_CREATED`, `AGENT_RUN_COMPLETED`, and `AGENT_RUN_FAILED` in `backend/src/main/java/com/aidesign/workspace/WorkspaceWebSocketHandler.java` per `specs/002-agent-collab-workspace/contracts/workspace-ws.md` (depends on T019, T020)
- [X] T023 [P] [US1] Update TypeScript domain models in `frontend/src/types/api.ts`, trim `frontend/src/api/studio.ts` to enabled style listing, and create typed workspace REST client in `frontend/src/api/workspace.ts` matching `specs/002-agent-collab-workspace/contracts/openapi.yaml`
- [X] T024 [P] [US1] Create unified WebSocket composable in `frontend/src/composables/useWorkspaceSocket.ts` handling connection auth, `SESSION_STATE_SYNC`, chat message stream, typewriter delta accumulation, collapsible tool steps, and `ARTIFACT_CREATED` updates per `specs/002-agent-collab-workspace/contracts/workspace-ws.md`
- [X] T025 [P] [US1] Build collapsible history session sidebar component in `frontend/src/components/SessionSidebarDrawer.vue` (list, create, switch, rename, delete sessions)
- [X] T026 [P] [US1] Build left chat panel component in `frontend/src/components/WorkspaceChatPanel.vue` (message feed, attachment thumbnails, reference image upload with `uploadValidation.ts`, style tag quick-picker, streaming typewriter bubble, and collapsible tool step cards)
- [X] T027 [US1] Assemble unified workspace page in `frontend/src/views/creator/WorkspaceView.vue` integrating `SessionSidebarDrawer`, preset selector (`GENERAL` / `IMAGE` / `COPYWRITING`), `WorkspaceChatPanel`, and basic right-side artifact preview (depends on T023, T024, T025, T026)
- [X] T028 [US1] Update creator navigation bar to 4 primary items (`创意工作台`, `灵感画廊`, `我的作品`, `额度充值`) in `frontend/src/layouts/CreatorLayout.vue` and configure `/workspace` plus legacy redirects (`/studio`, `/text-workshop`, `/whiteboard` → `/workspace`) in `frontend/src/router/index.ts` (depends on T027)

**Checkpoint**: User Story 1 (MVP) is complete and independently testable in solo mode.

---

## Phase 4: User Story 2 - 群聊式多人实时协作与 `@AI` 排队调度 (Priority: P1)

**Goal**: Enable seamless one-click solo-to-collab room upgrades (2–6 users, 8-char room code & invite link), group-chat broadcast, strict `@AI` trigger gating with group context injection, bounded 3-item FIFO queue (`QUEUE_FULL`), and owner-only collab close.

**Independent Test**: Creator A upgrades an existing solo session via「开启协作」, Creator B joins with the 8-char room code, verify plain messages broadcast without triggering AI or deducting credits, submit 4 rapid `@AI` requests verifying 3 queue sequentially and the 4th returns `QUEUE_FULL` while plain chat stays unblocked, and verify only Creator A can close collaboration while retaining solo history.

### Implementation for User Story 2

- [X] T029 [P] [US2] Add `EnableCollabRequest` DTO in `backend/src/main/java/com/aidesign/workspace/dto/EnableCollabRequest.java` enforcing `CreativeSession.max_participants` in `specs/002-agent-collab-workspace/data-model.md`
- [X] T030 [US2] Implement `enableCollab`, `closeCollab`, and `joinByRoomCode` (enforcing `CreativeSession.room_code`, `CreativeSession.collab_enabled`, `CreativeSession.collab_status`, `CreativeSession.max_participants` state transitions in `specs/002-agent-collab-workspace/data-model.md`) in `backend/src/main/java/com/aidesign/workspace/WorkspaceSessionService.java` and expose `POST /api/sessions/{sessionId}/collab/enable`, `POST /api/sessions/{sessionId}/collab/close`, `GET /api/sessions/join/{roomCode}` in `backend/src/main/java/com/aidesign/workspace/WorkspaceController.java` (depends on T029)
- [X] T031 [US2] Implement multi-participant connection tracking (2–6 distinct users cap, `ROOM_FULL`), owner-only close broadcast (`COLLAB_CLOSED`), and bounded 3-item per-session FIFO `@AI` queue (`MAX_PENDING_QUEUE_SIZE = 3`, serial handoff executor) in `backend/src/main/java/com/aidesign/workspace/SessionRuntimeRegistry.java`
- [X] T032 [US2] Enforce group-chat `@AI` gating (`SessionMessage.mention_ai` in `specs/002-agent-collab-workspace/data-model.md`), non-blocking plain message broadcast, `AGENT_QUEUE_UPDATED`, `QUEUE_FULL` error handling, and `PARTICIPANT_JOINED` / `PARTICIPANT_LEFT` events in `backend/src/main/java/com/aidesign/workspace/WorkspaceWebSocketHandler.java` (depends on T030, T031)
- [X] T033 [US2] Format collaborative room history with `[nickname]: content` prefixes (including non-`@AI` group messages) when hydrating AgentScope memory in `backend/src/main/java/com/aidesign/workspace/agent/CreativeAgentOrchestrator.java`
- [X] T034 [P] [US2] Extend `frontend/src/composables/useWorkspaceSocket.ts` and `frontend/src/components/WorkspaceChatPanel.vue` with `@AI` autocomplete popover, quick `@AI` button, sender nickname/avatar display, and live queue banner (`AI 处理中 · 队列等待 X/3`)
- [X] T035 [US2] Add collaboration header controls (enable collab dialog with 2–6 cap, copy invite link `/workspace?room=CODE`, join-by-code dialog + `?room=` URL auto-join, online participants list, leave room, owner-only close collab) in `frontend/src/views/creator/WorkspaceView.vue` (depends on T030, T034)

**Checkpoint**: User Stories 1 and 2 both work end-to-end across solo and multi-user group-chat collaboration.

---

## Phase 5: User Story 3 - 可选嵌入式协作白板与多模态画布上下文 (Priority: P2)

**Goal**: Embed the optional real-time collaborative whiteboard as a switchable right-side tab supporting background image loading (from artifacts or uploads), live multi-user stroke/background sync, auto-checked multimodal whiteboard context attachment, and direct snapshot saving to My Works.

**Independent Test**: Switch right panel to「协作白板」, draw a sketch and send with auto-checked「附带当前白板」to generate an image, click「载入到白板修改」on that artifact so two collaborators circle an area on the same synced canvas, trigger `@AI` to produce an updated version, and save a whiteboard snapshot directly to My Works.

### Implementation for User Story 3

- [X] T036 [US3] Extend `SessionRuntimeRegistry` in `backend/src/main/java/com/aidesign/workspace/SessionRuntimeRegistry.java` with per-session whiteboard strokes, monotonic `whiteboardSeq`, undo/clear operations, and `backgroundUrl` mirroring `CreativeSession.whiteboard_bg_url` in `specs/002-agent-collab-workspace/data-model.md`
- [X] T037 [US3] Handle `WB_STROKE_DRAW`, `WB_STROKE_UNDO`, `WB_CANVAS_CLEAR`, and `WB_SET_BACKGROUND` frames (validating session-owned `/api/files/...` background URL and persisting `CreativeSession.whiteboard_bg_url` in `specs/002-agent-collab-workspace/data-model.md`) plus broadcast `WB_*` events and include whiteboard state in `SESSION_STATE_SYNC` inside `backend/src/main/java/com/aidesign/workspace/WorkspaceWebSocketHandler.java` (depends on T036)
- [X] T038 [US3] Implement `POST /api/sessions/{sessionId}/whiteboard/snapshot-work` in `backend/src/main/java/com/aidesign/workspace/WorkspaceSessionService.java` and `WorkspaceController.java` creating a `Work` record enforcing `Work.work_type` (`WHITEBOARD_IMAGE`), `Work.title`, `Work.image_url`, and `Work.review_status` (`PRIVATE`) in `specs/002-agent-collab-workspace/data-model.md`
- [X] T039 [US3] Wire `whiteboardSnapshotKey` from `CHAT_SEND` into `CreativeAgentOrchestrator` (`backend/src/main/java/com/aidesign/workspace/agent/CreativeAgentOrchestrator.java`) as both a multimodal `ImageBlock` for DeepSeek vision understanding and an addressable `referenceImageId` for `generate_image`
- [X] T040 [P] [US3] Update `frontend/src/utils/whiteboardReducer.ts` and `frontend/src/composables/useWorkspaceSocket.ts` to handle `WB_STROKE_COMMITTED`, `WB_STROKE_UNDONE`, `WB_CANVAS_CLEARED`, and `WB_BACKGROUND_UPDATED` with `backgroundUrl` state
- [X] T041 [P] [US3] Upgrade `frontend/src/components/WhiteboardCanvas.vue` to render optional `backgroundUrl` beneath strokes, support clearing background, expose `hasContent` state, and export a composite (background + strokes) PNG blob
- [X] T042 [US3] Integrate right-panel dual tabs (`成品与版本` / `协作白板`), whiteboard snapshot-to-work modal, and auto-checked「附带当前白板」checkbox (auto-uploading composite PNG via `POST /api/sessions/{id}/attachments` before `CHAT_SEND`) in `frontend/src/views/creator/WorkspaceView.vue` and `frontend/src/components/WorkspaceChatPanel.vue` (depends on T038, T040, T041)

**Checkpoint**: Embedded whiteboard works in both solo and collaborative modes and feeds live visual context to the Agent.

---

## Phase 6: User Story 4 - 右侧成品版本管理、一键导出与按需保存 (Priority: P2)

**Goal**: Deliver full right-panel `v1/v2...` artifact version browsing, image comparison, load-to-whiteboard, set-as-reference, shared preset export (`9:16`, `1:1` avatar frame, `3:4`, `1:1`), inline text editing/copying, and explicit per-user "save to my works" ownership.

**Independent Test**: Produce multiple image and text versions in a session, filter and switch between old versions, verify none auto-enter「我的作品」, export an image artifact in preset sizes, edit & copy a text artifact, and have two collaborators independently save versions to their own「我的作品」with accurate ownership.

### Implementation for User Story 4

- [X] T043 [P] [US4] Refactor `backend/src/main/java/com/aidesign/work/WorkExportService.java` to expose shared `exportImageByUrl(String imageUrl, ExportPreset preset, FrameStyle frameStyle)` reused by both `Work` export and `SessionArtifact` export
- [X] T044 [P] [US4] Add artifact action DTOs (`UpdateTextArtifactRequest`, `SaveArtifactToWorkRequest`) in `backend/src/main/java/com/aidesign/workspace/dto/` enforcing `SessionArtifact.title`, `SessionArtifact.text_content`, `Work.title` in `specs/002-agent-collab-workspace/data-model.md`
- [X] T045 [US4] Implement artifact text editing, preset export, artifact-to-reference registration (`art_vN`), and explicit save-to-personal-works (`Work.work_type`, `Work.title`, `Work.image_url`, `Work.source_image_url`, `Work.style_template_id`, `Work.text_category`, `Work.text_content`, `Work.keywords`, `Work.review_status` in `specs/002-agent-collab-workspace/data-model.md`, owned by requesting user) in `backend/src/main/java/com/aidesign/workspace/WorkspaceSessionService.java` and `WorkspaceController.java` (`PATCH /api/sessions/{sessionId}/artifacts/{artifactId}`, `POST .../export`, `POST .../save-work`, `POST .../reference`) (depends on T043, T044)
- [X] T046 [P] [US4] Extend `frontend/src/components/ExportModal.vue` to support exporting both saved `workId` and workspace `(sessionId, artifactId)` artifacts via `frontend/src/api/workspace.ts`
- [X] T047 [P] [US4] Build right-panel artifact viewer and version timeline component in `frontend/src/components/WorkspaceArtifactPanel.vue` (type filter ALL/IMAGE/TEXT, `v1/v2...` selector, original vs generated comparison, load-to-whiteboard button, set-as-reference button, export trigger, inline text edit/save/copy, and save-to-my-works dialog with optional post-save jump to publish)
- [X] T048 [US4] Wire `WorkspaceArtifactPanel` events (`loadToWhiteboard`, `setAsReference`, `artifactUpdated`, unread new-version badge when viewing whiteboard tab) into `frontend/src/views/creator/WorkspaceView.vue` (depends on T045, T046, T047)

**Checkpoint**: Full artifact versioning, preset export, and explicit collaborator work ownership are operational.

---

## Phase 7: User Story 5 - 灵感画廊全站公开展示与轻社交社区互动 (Priority: P2)

**Goal**: Ensure seamless connection between saved workspace works, personal submission/admin moderation, and the public Inspiration Gallery with category/sort browsing, deduplicated likes, 1–300 char comments, and one-click inspiration jump back to the workspace.

**Independent Test**: Save an image and a text work from the workspace, publish them from「我的作品」, approve in Admin Console, browse `/gallery` as a guest (category & sort filters), log in as another user to toggle like (deduplicated) and post comments, and click「以此为灵感去创作」to launch `/workspace` with pre-populated inspiration context.

### Implementation for User Story 5

- [X] T049 [US5] Verify and adjust `backend/src/main/java/com/aidesign/gallery/GalleryService.java` and `backend/src/main/java/com/aidesign/work/WorkService.java` so `STYLE_IMAGE` works saved from text-to-image artifacts (nullable `Work.source_image_url`), `WHITEBOARD_IMAGE`, and `CREATIVE_TEXT` publish cleanly (`Work.review_status`), enforce `WorkLike.work_id`/`WorkLike.user_id` uniqueness and `WorkComment.content` bounds in `specs/002-agent-collab-workspace/data-model.md`
- [X] T050 [P] [US5] Enhance `frontend/src/views/creator/GalleryView.vue` detail drawer with style/category tags, copy-text action, and「以此为灵感去创作」button routing to `/workspace` with inspiration query parameters (`inspireStyleId`, `inspirePrompt`, `inspirePreset`)
- [X] T051 [P] [US5] Update `frontend/src/views/creator/MyWorksView.vue` labels and empty-state CTA to point to `/workspace` (`AI 图像` / `白板快照` / `创意文本`) while preserving export and publish-to-gallery moderation status flows
- [X] T052 [US5] Handle incoming gallery inspiration query parameters (`inspireStyleId`, `inspirePrompt`, `inspirePreset`) on mount in `frontend/src/views/creator/WorkspaceView.vue` to pre-select preset/style and prefill input draft (depends on T050)

**Checkpoint**: End-to-end Inspiration Gallery showcase, light-social likes/comments, and inspiration-to-creation loop are verified.

---

## Phase 8: User Story 6 - 按 Token 计费、点数充值与后台运营监控 (Priority: P3)

**Goal**: Enforce transparent token-to-credit billing (`ceil(totalTokens / tokensPerCredit)`) plus atomic +2 credit deduction & failure refund for `generate_image` strictly on the `@AI` trigger user, log exact token metrics in `ai_call_logs`, and surface token statistics on the Admin Dashboard.

**Independent Test**: Execute a plain chat turn and an image-generating turn (including a simulated image failure), verify exact token-rounded deduction + image fee/refund strictly on the `@AI` trigger user, replay a recharge callback verifying idempotency, and confirm `/admin/dashboard` matches `ai_call_logs` token & call counts with 0% error.

### Implementation for User Story 6

- [X] T053 [US6] Wire pre-run balance guard (`User.credits >= 1`), post-run token rounding (`ceil(totalTokens / tokensPerCredit)` with character fallback estimator when upstream omits `ChatUsage`), non-negative atomic deduction via `UserCreditService.deductCreditsUpToAvailable`, `AGENT_CHAT` audit logging (`AiCallLog.prompt_tokens`, `AiCallLog.completion_tokens`, `AiCallLog.total_tokens`, `AiCallLog.session_id` in `specs/002-agent-collab-workspace/data-model.md`), and unicast `CREDITS_UPDATED` push in `backend/src/main/java/com/aidesign/workspace/agent/CreativeAgentOrchestrator.java` and `WorkspaceWebSocketHandler.java`
- [X] T054 [US6] Wire atomic 2-credit pre-deduction, insufficient-credit tool error response, failure/timeout refund, and `IMAGE_GENERATION` / `COPYWRITING_DRAFT` audit logging (`AiCallLog.capability` in `specs/002-agent-collab-workspace/data-model.md`) on the triggering user in `backend/src/main/java/com/aidesign/workspace/agent/CreativeAgentToolkit.java`
- [X] T055 [P] [US6] Extend `backend/src/main/java/com/aidesign/admin/dto/DashboardMetricsDto.java` and `backend/src/main/java/com/aidesign/admin/DashboardMetricsService.java` to aggregate and return overall `totalTokens`, daily `totalTokens`, and per-capability `totalTokens` from `AiCallLog.total_tokens` in `specs/002-agent-collab-workspace/data-model.md`
- [X] T056 [P] [US6] Update `frontend/src/types/api.ts`, `frontend/src/composables/useWorkspaceSocket.ts`, and `frontend/src/components/WorkspaceChatPanel.vue` to sync `CREDITS_UPDATED` into `creatorAuth` store and display subtle per-message token & credit usage metadata (plus insufficient-credits redirect prompt to `/recharge`)
- [X] T057 [P] [US6] Update `frontend/src/views/admin/AdminDashboardView.vue` with new `AiCapability` Chinese labels (`AGENT_CHAT`, `IMAGE_GENERATION`, `COPYWRITING_DRAFT`), a `总消耗 Token` KPI card, and per-capability Token column
- [X] T058 [US6] Verify existing recharge & idempotent payment callback flow (`backend/src/main/java/com/aidesign/payment/*`, `frontend/src/views/creator/RechargeView.vue`) interoperates seamlessly with updated credit balances (depends on T053, T056)

**Checkpoint**: All 6 user stories are functionally complete with exact token billing and admin observability.

---

## Phase 9: Polish, Automated Tests & Cross-Cutting Verification

**Purpose**: Replace obsolete test suites with comprehensive v2.0 backend & frontend tests, clean up remaining references, and run full verification per `quickstart.md`.

- [X] T059 [P] Update `backend/src/test/java/com/aidesign/ai/AiImageClientTest.java` to cover both text-to-image (no reference) and image-to-image/whiteboard redraw across supported protocols
- [X] T060 [P] Create `backend/src/test/java/com/aidesign/workspace/CreativeAgentOrchestratorTest.java` testing AgentScope `ReActAgent` multi-turn tool orchestration (`list_style_templates`, `generate_image`, `publish_copy_version`), multimodal `ImageBlock` input, and `maxIters` guard with mocked `ChatModel` & `AiImageClient`
- [X] T061 [P] Create `backend/src/test/java/com/aidesign/workspace/WorkspaceSessionApiTest.java` testing session CRUD, attachment validation, collab enable/join/close permissions, artifact edit/export/save-work ownership, and disabled-user blocking
- [X] T062 [P] Replace legacy `WhiteboardWsIntegrationTest.java` with `backend/src/test/java/com/aidesign/workspace/WorkspaceWsCollabIntegrationTest.java` covering solo streaming, group chat `@AI` gating, 3-item FIFO queue (`QUEUE_FULL` on 4th), whiteboard stroke/background sync, and owner-only collab close
- [X] T063 [P] Replace legacy `AiBillingIntegrationTest.java` with `backend/src/test/java/com/aidesign/ai/TokenBillingIntegrationTest.java` and update `backend/src/test/java/com/aidesign/admin/AdminDashboardAccuracyIntegrationTest.java` to verify token-to-credit rounding, image tool +2 credit deduct/refund, multiplayer `@AI` payer attribution, and 0% dashboard discrepancy
- [X] T064 [P] Update frontend Vitest suites (`frontend/tests/whiteboardReducer.test.ts`, `frontend/tests/routerAuth.test.ts`) and add `frontend/tests/workspaceStore.test.ts` covering `@AI` trigger detection, streaming delta accumulation, tool steps, and queue state
- [X] T065 Run full backend test suite (`cd backend && mvn test`) including preserved `GalleryModerationIntegrationTest`, `PaymentIdempotencyIntegrationTest`, and `AdminApiIntegrationTest`, and resolve any failures (depends on T059–T063)
- [X] T066 Run full frontend test and production build (`cd frontend && npm test && npm run build`) and verify all checklist items against `specs/002-agent-collab-workspace/quickstart.md` (depends on T064, T065)

---

## Dependencies & Execution Order

### Phase Dependencies

- **Phase 1 (Setup)**: Starts immediately.
- **Phase 2 (Foundational)**: Depends on Phase 1; **BLOCKS** all user stories (`US1`–`US6`).
- **Phase 3 (`US1` — P1 MVP)**: Depends on Phase 2. Establishes core workspace, AgentScope ReAct runner, and solo WebSocket streaming.
- **Phase 4 (`US2` — P1)**: Depends on `US1` (`WorkspaceSessionService`, `WorkspaceWebSocketHandler`, `WorkspaceView`).
- **Phase 5 (`US3` — P2)**: Depends on `US1` (and coordinates with `US2` for multiplayer sync).
- **Phase 6 (`US4` — P2)**: Depends on `US1` (independent of `US2`/`US3`, integrates load-to-whiteboard hook with `US3`).
- **Phase 7 (`US5` — P2)**: Depends on `US4` (save-to-works feed) and `US1` (`/workspace` inspiration mount).
- **Phase 8 (`US6` — P3)**: Depends on `US1` & `US2` (Agent runner, toolkit, and multiplayer `@AI` trigger attribution).
- **Phase 9 (Polish & Verification)**: Depends on completion of `US1`–`US6`.

### Parallel Opportunities

- **Phase 2**: T007, T008, T009, T010, T011, T012, T013 touch independent Java files and can execute in parallel once T006 schema is defined.
- **US1**: Backend (`T015`, `T016`, `T017`, `T018`) and Frontend (`T023`, `T024`, `T025`, `T026`) can execute concurrently.
- **US3 & US4**: Can be developed in parallel after `US1` (e.g., backend whiteboard sync `T036`–`T039` alongside artifact export/save `T043`–`T045`, and `WhiteboardCanvas.vue` `T040`–`T041` alongside `WorkspaceArtifactPanel.vue` `T046`–`T047`).
- **Phase 9**: All test suites (`T059`–`T064`) can be written in parallel before final verification runs (`T065`–`T066`).

### Parallel Example: User Story 1

```bash
# Backend AgentScope building blocks in parallel:
Task: "T015 [P] [US1] Create workspace REST & WebSocket DTOs in backend/src/main/java/com/aidesign/workspace/dto/"
Task: "T016 [P] [US1] Implement CreativeAgentPromptFactory in backend/src/main/java/com/aidesign/workspace/agent/CreativeAgentPromptFactory.java"
Task: "T017 [P] [US1] Implement CreativeAgentToolkit in backend/src/main/java/com/aidesign/workspace/agent/CreativeAgentToolkit.java"
Task: "T018 [P] [US1] Implement TokenUsageTrackingHook in backend/src/main/java/com/aidesign/workspace/agent/TokenUsageTrackingHook.java"

# Frontend workspace building blocks in parallel:
Task: "T023 [P] [US1] Create typed workspace REST client in frontend/src/api/workspace.ts"
Task: "T024 [P] [US1] Create unified WebSocket composable in frontend/src/composables/useWorkspaceSocket.ts"
Task: "T025 [P] [US1] Build SessionSidebarDrawer in frontend/src/components/SessionSidebarDrawer.vue"
Task: "T026 [P] [US1] Build WorkspaceChatPanel in frontend/src/components/WorkspaceChatPanel.vue"
```

---

## Implementation Strategy

### MVP First (Phase 1 → Phase 2 → Phase 3 `US1`)

1. Complete Setup (`.gitignore` fix, AgentScope Java 2.0.5 dependencies, legacy cleanup).
2. Complete Foundational (`StorageService`, Flyway `V3`, entities, `AiImageClient`, `AgentScopeConfig`, `SessionRuntimeRegistry`).
3. Complete `US1` to deliver a working solo multi-turn multimodal ReAct creative workspace with streaming & versioned image/copy artifacts.
4. **STOP & VALIDATE**: Confirm solo chat, tool calling, streaming, and persistence work cleanly.

### Incremental Delivery

1. Layer **`US2`** (seamless collaboration, `@AI` gating, 3-item FIFO queue) → validate multiplayer room lifecycle.
2. Layer **`US3`** (embedded whiteboard + background image + multimodal context) & **`US4`** (version comparison, preset export, save-to-works) → validate full creative loop.
3. Layer **`US5`** (Inspiration Gallery integration & inspiration jump) & **`US6`** (token billing + Admin Dashboard token metrics) → complete platform loop.
4. Execute **Phase 9** test suites and `quickstart.md` validation gate.

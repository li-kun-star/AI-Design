# WebSocket Contract: Unified AI Creative Workspace & Real-Time Collaboration

**Endpoint**: `ws://<host>:8080/ws/sessions/{sessionId}?token=<userJwt>`  
**Protocol**: Raw WebSocket UTF-8 JSON frames (`TextWebSocketHandler`)  
**Spec Trace**: `FR-009`, `FR-011`–`FR-018`, `FR-027`, `SC-002`, `SC-003`

---

## 1. Connection Handshake & Access Validation

On `afterConnectionEstablished`:
1. Validate `token` as a valid `ROLE_USER` JWT and verify `User.status == ACTIVE` (`FR-003`). Close with `4001` (`UNAUTHORIZED` or `ACCOUNT_DISABLED`) on failure.
2. Verify `sessionId` exists in `creative_sessions`. Close with `4004` (`SESSION_NOT_FOUND`) if absent.
3. Verify authorization:
   - If `session.ownerUserId == user.id`: always allowed (both solo and collaborative mode).
   - Otherwise: allowed **only** when `session.collabEnabled == true && session.collabStatus == ACTIVE`. Close with `4003` (`COLLAB_NOT_ACTIVE`) otherwise.
4. When `session.collabEnabled == true`, acquire session lock and verify distinct online participant count does not exceed `session.maxParticipants` (`2..6`, `FR-011`). Close with `4009` (`ROOM_FULL`) if full.
5. Record daily user activity (`user_daily_activity`), send `SESSION_STATE_SYNC` to the newly connected client, and if `collabEnabled == true` broadcast `PARTICIPANT_JOINED` to peer connections.

---

## 2. Client → Server Messages

### 2.1 `CHAT_SEND` (Send Solo / Group Chat Message, Optionally Trigger `@AI`)

```json
{
  "type": "CHAT_SEND",
  "clientMessageId": "uuid-v4",
  "content": "@AI 请把白板红圈里的路灯改成赛博霓虹风格，并配一句小红书文案",
  "mentionAi": true,
  "attachmentKeys": ["img_1"],
  "whiteboardSnapshotKey": "wb_2",
  "styleTemplateId": 1
}
```

- `content`: Required trimmed string, `1..2000` characters.
- `mentionAi`: Boolean.
  - When `session.collabEnabled == false` (solo mode): server treats every message as triggering the Agent regardless of `mentionAi` (`FR-012`).
  - When `session.collabEnabled == true` (group chat mode): server triggers the Agent **only** when `mentionAi == true` OR `content` contains `@AI` (case-insensitive boundary match). Otherwise persists and broadcasts as plain group chat with zero credit cost (`FR-012`).
- `attachmentKeys`: Optional array (max 4 items) of `session_attachments.attachment_key` belonging to this `sessionId`.
- `whiteboardSnapshotKey`: Optional `session_attachments.attachment_key` (`WHITEBOARD_SNAPSHOT`) belonging to this `sessionId` (`FR-018`).
- `styleTemplateId`: Optional enabled `style_templates.id`.

**Pre-trigger Boundary Checks** (only when message triggers Agent):
- Verify requesting user `status == ACTIVE` (`4001` close if disabled).
- Verify requesting user `credits >= 1`; otherwise send `ERROR` (`code: "INSUFFICIENT_CREDITS"`) without enqueueing (`FR-027`).
- Verify pending queue size `< 3`; otherwise send `ERROR` (`code: "QUEUE_FULL"`, message `"AI 当前排队任务已达上限（3 条），请稍候再 @AI"`) without losing the persisted user message or blocking chat (`FR-014`).

### 2.2 `WB_STROKE_DRAW` (Draw Brush / Eraser Stroke)

```json
{
  "type": "WB_STROKE_DRAW",
  "clientStrokeId": "uuid-v4",
  "tool": "PEN",
  "color": "#EF4444",
  "lineWidth": 4,
  "points": [
    { "x": 120.5, "y": 240.0 },
    { "x": 128.0, "y": 248.5 }
  ]
}
```

- `tool`: `"PEN" | "ERASER"` (`FR-016`)
- `color`: Hex `#RRGGBB` (required for `PEN`)
- `lineWidth`: Integer `1..40`
- `points`: Array of `{ x, y }`, length `1..2000`

### 2.3 `WB_STROKE_UNDO` (Undo Last Stroke)

```json
{ "type": "WB_STROKE_UNDO" }
```

### 2.4 `WB_CANVAS_CLEAR` (Clear Whiteboard Strokes)

```json
{ "type": "WB_CANVAS_CLEAR" }
```

### 2.5 `WB_SET_BACKGROUND` (Load or Clear Whiteboard Background Image)

```json
{
  "type": "WB_SET_BACKGROUND",
  "imageUrl": "/api/files/generated/20261214_abc.png"
}
```

- `imageUrl`: Nullable string. When non-null, MUST be a stored `/api/files/...` image URL belonging to an artifact or attachment of this session (`FR-017`). When `null`, clears the background image back to blank white canvas.

---

## 3. Server → Client Messages

### 3.1 `SESSION_STATE_SYNC` (Sent Immediately on Join / Reconnect)

```json
{
  "type": "SESSION_STATE_SYNC",
  "sessionId": 42,
  "collabEnabled": true,
  "collabStatus": "ACTIVE",
  "roomCode": "AB12CD34",
  "maxParticipants": 6,
  "participants": [
    { "userId": 1, "nickname": "Alice", "isOwner": true },
    { "userId": 2, "nickname": "Bob", "isOwner": false }
  ],
  "agentRunning": true,
  "pendingQueueSize": 1,
  "maxQueueSize": 3,
  "whiteboard": {
    "seq": 14,
    "backgroundUrl": "/api/files/generated/20261214_abc.png",
    "strokes": [
      {
        "seq": 12,
        "authorUserId": 1,
        "tool": "PEN",
        "color": "#EF4444",
        "lineWidth": 4,
        "points": [{ "x": 10, "y": 20 }, { "x": 30, "y": 40 }]
      }
    ]
  }
}
```

### 3.2 `CHAT_MESSAGE_CREATED` (Broadcast User Message)

```json
{
  "type": "CHAT_MESSAGE_CREATED",
  "clientMessageId": "uuid-v4",
  "message": {
    "id": 101,
    "sessionId": 42,
    "senderType": "USER",
    "senderUserId": 2,
    "senderNickname": "Bob",
    "content": "@AI 请把白板红圈里的路灯改成赛博霓虹风格",
    "mentionAi": true,
    "attachments": [
      { "attachmentKey": "wb_2", "sourceType": "WHITEBOARD_SNAPSHOT", "fileUrl": "/api/files/whiteboard/wb2.png" }
    ],
    "toolSteps": [],
    "promptTokens": 0,
    "completionTokens": 0,
    "totalTokens": 0,
    "creditsCharged": 0,
    "createdAt": "2026-12-14T14:20:00.123Z"
  }
}
```

### 3.3 `AGENT_QUEUE_UPDATED` (Broadcast Queue Depth Change)

```json
{
  "type": "AGENT_QUEUE_UPDATED",
  "agentRunning": true,
  "pendingQueueSize": 2,
  "maxQueueSize": 3
}
```

### 3.4 `AGENT_RUN_STARTED` (Broadcast Start of an Agent Turn)

```json
{
  "type": "AGENT_RUN_STARTED",
  "runId": "run-uuid",
  "triggerMessageId": 101,
  "triggerUserId": 2,
  "triggerNickname": "Bob"
}
```

### 3.5 `AGENT_TOOL_START` / `AGENT_TOOL_RESULT` (Collapsible Tool Step Events)

```json
{
  "type": "AGENT_TOOL_START",
  "runId": "run-uuid",
  "stepIndex": 1,
  "toolName": "generate_image",
  "label": "正在调用生图模型生成新版本..."
}
```

```json
{
  "type": "AGENT_TOOL_RESULT",
  "runId": "run-uuid",
  "stepIndex": 1,
  "toolName": "generate_image",
  "status": "SUCCESS",
  "summary": "已生成图片成品 v2",
  "durationMs": 6420,
  "artifactVersion": 2
}
```

### 3.6 `AGENT_TEXT_DELTA` (Streaming Typewriter Chunks)

```json
{
  "type": "AGENT_TEXT_DELTA",
  "runId": "run-uuid",
  "delta": "已根据白板标注将路灯替换为赛博霓虹光效..."
}
```

### 3.7 `ARTIFACT_CREATED` (Broadcast New Right-Panel Version)

```json
{
  "type": "ARTIFACT_CREATED",
  "runId": "run-uuid",
  "artifact": {
    "id": 55,
    "sessionId": 42,
    "versionNo": 2,
    "artifactType": "IMAGE",
    "title": "赛博霓虹街景 v2",
    "imageUrl": "/api/files/generated/v2.png",
    "sourceImageUrl": "/api/files/whiteboard/wb2.png",
    "styleTemplateId": 1,
    "styleName": "赛博霓虹",
    "createdByUserId": 2,
    "createdByNickname": "Bob",
    "createdAt": "2026-12-14T14:20:07.000Z"
  }
}
```

### 3.8 `AGENT_RUN_COMPLETED` / `AGENT_RUN_FAILED`

```json
{
  "type": "AGENT_RUN_COMPLETED",
  "runId": "run-uuid",
  "message": {
    "id": 102,
    "sessionId": 42,
    "senderType": "ASSISTANT",
    "content": "已根据白板标注将路灯替换为赛博霓虹光效，并同步生成了新版小红书文案。",
    "toolSteps": [
      { "stepIndex": 1, "toolName": "generate_image", "status": "SUCCESS", "summary": "已生成图片成品 v2", "durationMs": 6420, "artifactVersion": 2 }
    ],
    "promptTokens": 1240,
    "completionTokens": 210,
    "totalTokens": 1450,
    "creditsCharged": 4,
    "createdAt": "2026-12-14T14:20:09.100Z"
  }
}
```

```json
{
  "type": "AGENT_RUN_FAILED",
  "runId": "run-uuid",
  "code": "AI_SERVICE_ERROR",
  "message": "智能体服务调用失败，请稍后重试（预扣生图点数已退还）"
}
```

### 3.9 Whiteboard Sync Broadcasts

- `WB_STROKE_COMMITTED`: `{ type, seq, authorUserId, clientStrokeId, tool, color, lineWidth, points }`
- `WB_STROKE_UNDONE`: `{ type, seq, removedSeq, actorUserId }`
- `WB_CANVAS_CLEARED`: `{ type, seq, actorUserId }`
- `WB_BACKGROUND_UPDATED`: `{ type, seq, backgroundUrl, actorUserId }`

### 3.10 Collaboration & Billing Notifications

- `PARTICIPANT_JOINED` / `PARTICIPANT_LEFT`: `{ type, participants: [...] }`
- `COLLAB_CLOSED`: `{ type: "COLLAB_CLOSED", reason: "OWNER_CLOSED" }` (sent to non-owner peers before closing their sockets with `4004`; owner stays connected in solo mode with updated `SESSION_STATE_SYNC`)
- `CREDITS_UPDATED` (unicast to triggering user's open connections): `{ type: "CREDITS_UPDATED", remainingCredits: 16 }`
- `ERROR` (unicast): `{ type: "ERROR", code: "INVALID_PAYLOAD" | "QUEUE_FULL" | "INSUFFICIENT_CREDITS" | "FORBIDDEN", message: "..." }`

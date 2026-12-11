# WebSocket Contract: Real-Time Collaborative Whiteboard

**Endpoint**: `ws://<host>:8080/ws/whiteboard/{roomCode}?token=<userJwt>`  
**Protocol**: Raw WebSocket UTF-8 JSON frames (`TextWebSocketHandler`)  
**Spec Trace**: `FR-010`, `FR-011`, `FR-012`, `SC-004`

## Connection Handshake Validation (Boundary Checks)

During WebSocket handshake / `afterConnectionEstablished`:
1. Validate `token` as a valid `ROLE_USER` JWT and verify `User.status == ACTIVE` (`FR-003`). Reject with close code `4001` (`ACCOUNT_DISABLED` / `UNAUTHORIZED`) otherwise.
2. Verify `roomCode` exists in `whiteboard_rooms` and `status == ACTIVE`. Reject with close code `4004` (`ROOM_CLOSED` or `ROOM_NOT_FOUND`) if missing/closed.
3. Acquire room lock and verify `activeSessions.size() < maxParticipants` (default 6, `FR-010`). Reject with close code `4009` (`ROOM_FULL`) if full.
4. On acceptance, server immediately sends `STATE_SYNC` containing current ordered strokes and active participant list, and broadcasts `PARTICIPANT_JOINED` to other active sessions.

---

## Client → Server Messages

### 1. `STROKE_DRAW` (Draw Brush or Eraser Stroke)

```json
{
  "type": "STROKE_DRAW",
  "clientStrokeId": "uuid-v4",
  "tool": "PEN",
  "color": "#1E293B",
  "lineWidth": 4,
  "points": [
    { "x": 120.5, "y": 240.0 },
    { "x": 124.0, "y": 245.5 }
  ]
}
```

- `tool`: `"PEN" | "ERASER"` (`FR-011`)
- `color`: Hex `#RRGGBB` (required for `PEN`)
- `lineWidth`: Integer `1..40`
- `points`: Array of `{ x, y }` normalized or canvas coordinates (`1..2000` points per stroke)

### 2. `STROKE_UNDO` (Undo Last Stroke)

```json
{
  "type": "STROKE_UNDO"
}
```

- Removes the latest active stroke from the room stroke sequence (either global top or user's latest stroke, determined deterministically server-side; MVP pops the latest stroke authored by requesting user, or room top if none, with `seq` broadcast).

### 3. `CANVAS_CLEAR` (Clear Whiteboard)

```json
{
  "type": "CANVAS_CLEAR"
}
```

- Clears all strokes in the room and broadcasts `CANVAS_CLEARED` with the new monotonic `seq`.

---

## Server → Client Messages

### 1. `STATE_SYNC` (Sent on Join / Reconnect)

```json
{
  "type": "STATE_SYNC",
  "roomCode": "AB12CD34",
  "seq": 14,
  "participants": [
    { "userId": 1, "nickname": "Alice" },
    { "userId": 2, "nickname": "Bob" }
  ],
  "strokes": [
    {
      "seq": 12,
      "authorUserId": 1,
      "tool": "PEN",
      "color": "#1E293B",
      "lineWidth": 4,
      "points": [{ "x": 10, "y": 20 }, { "x": 30, "y": 40 }]
    }
  ]
}
```

### 2. `STROKE_COMMITTED` (Broadcast on `STROKE_DRAW`)

```json
{
  "type": "STROKE_COMMITTED",
  "seq": 15,
  "authorUserId": 2,
  "clientStrokeId": "uuid-v4",
  "tool": "PEN",
  "color": "#FF5722",
  "lineWidth": 6,
  "points": [{ "x": 50, "y": 60 }, { "x": 80, "y": 90 }]
}
```

### 3. `STROKE_UNDONE` (Broadcast on `STROKE_UNDO`)

```json
{
  "type": "STROKE_UNDONE",
  "seq": 16,
  "removedSeq": 15,
  "actorUserId": 2
}
```

### 4. `CANVAS_CLEARED` (Broadcast on `CANVAS_CLEAR`)

```json
{
  "type": "CANVAS_CLEARED",
  "seq": 17,
  "actorUserId": 1
}
```

### 5. `PARTICIPANT_JOINED` / `PARTICIPANT_LEFT`

```json
{
  "type": "PARTICIPANT_JOINED",
  "participants": [{ "userId": 1, "nickname": "Alice" }, { "userId": 2, "nickname": "Bob" }]
}
```

### 6. `ROOM_CLOSED`

```json
{
  "type": "ROOM_CLOSED",
  "reason": "OWNER_CLOSED"
}
```

- `reason`: `"OWNER_CLOSED" | "IDLE_TIMEOUT"`. Followed by server closing all sessions with close code `4004`.

### 7. `ERROR`

```json
{
  "type": "ERROR",
  "code": "INVALID_PAYLOAD",
  "message": "Stroke points must contain between 1 and 2000 coordinates."
}
```

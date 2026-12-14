import { onBeforeUnmount, reactive, ref } from 'vue'
import { useCreatorAuthStore } from '@/stores/creatorAuth'
import {
  applyWhiteboardMessage,
  createInitialWhiteboardState,
  type WhiteboardState,
  type WsParticipant,
  type WsPoint
} from '@/utils/whiteboardReducer'
import type {
  CollabStatus,
  SessionArtifactItem,
  SessionMessageItem,
  ToolStepItem
} from '@/types/api'

export interface StreamingRunState {
  runId: string
  triggerUserId: number
  triggerNickname: string
  content: string
  toolSteps: ToolStepItem[]
}

export interface WorkspaceRuntimeState {
  connected: boolean
  collabEnabled: boolean
  collabStatus: CollabStatus
  roomCode: string | null
  maxParticipants: number
  participants: WsParticipant[]
  agentRunning: boolean
  pendingQueueSize: number
  maxQueueSize: number
  streamingRun: StreamingRunState | null
  whiteboard: WhiteboardState
}

export interface WorkspaceSocketCallbacks {
  onChatMessage?: (message: SessionMessageItem) => void
  onArtifactCreated?: (artifact: SessionArtifactItem) => void
  onAgentCompleted?: (message: SessionMessageItem) => void
  onAgentFailed?: (code: string, message: string) => void
  onCollabClosed?: (reason: string) => void
  onCollabStateChanged?: (payload: {
    collabEnabled: boolean
    collabStatus: CollabStatus
    roomCode: string | null
    maxParticipants: number
  }) => void
  onError?: (code: string, message: string) => void
}

export function createInitialRuntimeState(): WorkspaceRuntimeState {
  return {
    connected: false,
    collabEnabled: false,
    collabStatus: 'SOLO',
    roomCode: null,
    maxParticipants: 6,
    participants: [],
    agentRunning: false,
    pendingQueueSize: 0,
    maxQueueSize: 3,
    streamingRun: null,
    whiteboard: createInitialWhiteboardState()
  }
}

export function applyAgentStreamEvent(
  state: WorkspaceRuntimeState,
  payload: Record<string, any>
): void {
  switch (payload.type) {
    case 'AGENT_QUEUE_UPDATED':
      state.agentRunning = Boolean(payload.agentRunning)
      state.pendingQueueSize = Number(payload.pendingQueueSize ?? 0)
      state.maxQueueSize = Number(payload.maxQueueSize ?? 3)
      break
    case 'AGENT_RUN_STARTED':
      state.agentRunning = true
      state.streamingRun = {
        runId: String(payload.runId),
        triggerUserId: Number(payload.triggerUserId),
        triggerNickname: String(payload.triggerNickname ?? ''),
        content: '',
        toolSteps: []
      }
      break
    case 'AGENT_TOOL_START':
      if (state.streamingRun && state.streamingRun.runId === payload.runId) {
        state.streamingRun.toolSteps.push({
          stepIndex: Number(payload.stepIndex),
          toolName: String(payload.toolName),
          status: 'RUNNING',
          summary: String(payload.label ?? '正在执行工具...'),
          durationMs: 0,
          artifactVersion: null
        })
      }
      break
    case 'AGENT_TOOL_RESULT':
      if (state.streamingRun && state.streamingRun.runId === payload.runId) {
        const idx = state.streamingRun.toolSteps.findIndex((s) => s.stepIndex === Number(payload.stepIndex))
        const updated: ToolStepItem = {
          stepIndex: Number(payload.stepIndex),
          toolName: String(payload.toolName),
          status: payload.status === 'FAILED' ? 'FAILED' : 'SUCCESS',
          summary: String(payload.summary ?? ''),
          durationMs: Number(payload.durationMs ?? 0),
          artifactVersion: payload.artifactVersion != null ? Number(payload.artifactVersion) : null
        }
        if (idx >= 0) {
          state.streamingRun.toolSteps[idx] = updated
        } else {
          state.streamingRun.toolSteps.push(updated)
        }
      }
      break
    case 'AGENT_TEXT_DELTA':
      if (state.streamingRun && state.streamingRun.runId === payload.runId) {
        state.streamingRun.content += String(payload.delta ?? '')
      }
      break
    case 'AGENT_RUN_COMPLETED':
    case 'AGENT_RUN_FAILED':
      if (state.streamingRun && state.streamingRun.runId === payload.runId) {
        state.streamingRun = null
      }
      break
  }
}

export function detectAiMention(content: string): boolean {
  return /(^|\s)@ai(\b|\s|$|助手|智能体)/i.test(content)
}

export function useWorkspaceSocket(callbacks: WorkspaceSocketCallbacks) {
  const auth = useCreatorAuthStore()
  const state = reactive<WorkspaceRuntimeState>(createInitialRuntimeState())
  const activeSessionId = ref<number | null>(null)
  let socket: WebSocket | null = null

  function connect(sessionId: number) {
    disconnect()
    activeSessionId.value = sessionId
    Object.assign(state, createInitialRuntimeState())

    const protocol = window.location.protocol === 'https:' ? 'wss' : 'ws'
    const wsUrl = `${protocol}://${window.location.host}/ws/sessions/${sessionId}?token=${encodeURIComponent(
      auth.token ?? ''
    )}`
    socket = new WebSocket(wsUrl)

    socket.onopen = () => {
      state.connected = true
    }

    socket.onmessage = (event) => {
      try {
        const payload = JSON.parse(event.data) as Record<string, any>
        handleServerPayload(payload)
      } catch {
        callbacks.onError?.('INVALID_PAYLOAD', '收到无效的实时消息')
      }
    }

    socket.onclose = (event) => {
      state.connected = false
      if (event.code === 4009) {
        callbacks.onError?.('ROOM_FULL', '协作房间人数已满（最多 6 人）')
      } else if (event.code === 4003) {
        callbacks.onError?.('COLLAB_NOT_ACTIVE', '该会话未开启协作或已关闭')
      } else if (event.code === 4001) {
        callbacks.onError?.('UNAUTHORIZED', '认证已失效或账号已被禁用')
      }
    }
  }

  function handleServerPayload(payload: Record<string, any>) {
    switch (payload.type) {
      case 'SESSION_STATE_SYNC':
        state.collabEnabled = Boolean(payload.collabEnabled)
        state.collabStatus = payload.collabStatus as CollabStatus
        state.roomCode = payload.roomCode ?? null
        state.maxParticipants = Number(payload.maxParticipants ?? 6)
        state.participants = [...(payload.participants ?? [])]
        state.agentRunning = Boolean(payload.agentRunning)
        state.pendingQueueSize = Number(payload.pendingQueueSize ?? 0)
        state.maxQueueSize = Number(payload.maxQueueSize ?? 3)
        state.whiteboard = applyWhiteboardMessage(state.whiteboard, {
          type: 'WB_STATE_SYNC',
          seq: Number(payload.whiteboard?.seq ?? 0),
          backgroundUrl: payload.whiteboard?.backgroundUrl ?? null,
          participants: state.participants,
          strokes: payload.whiteboard?.strokes ?? []
        })
        callbacks.onCollabStateChanged?.({
          collabEnabled: state.collabEnabled,
          collabStatus: state.collabStatus,
          roomCode: state.roomCode,
          maxParticipants: state.maxParticipants
        })
        break
      case 'COLLAB_STATE_UPDATED':
        state.collabEnabled = Boolean(payload.collabEnabled)
        state.collabStatus = payload.collabStatus as CollabStatus
        state.roomCode = payload.roomCode ?? null
        state.maxParticipants = Number(payload.maxParticipants ?? 6)
        state.participants = [...(payload.participants ?? [])]
        state.agentRunning = Boolean(payload.agentRunning)
        state.pendingQueueSize = Number(payload.pendingQueueSize ?? 0)
        callbacks.onCollabStateChanged?.({
          collabEnabled: state.collabEnabled,
          collabStatus: state.collabStatus,
          roomCode: state.roomCode,
          maxParticipants: state.maxParticipants
        })
        break
      case 'PARTICIPANT_JOINED':
      case 'PARTICIPANT_LEFT':
        state.participants = [...(payload.participants ?? [])]
        state.whiteboard = applyWhiteboardMessage(state.whiteboard, {
          type: payload.type,
          participants: state.participants
        })
        break
      case 'CHAT_MESSAGE_CREATED':
        callbacks.onChatMessage?.(payload.message as SessionMessageItem)
        break
      case 'AGENT_QUEUE_UPDATED':
      case 'AGENT_RUN_STARTED':
      case 'AGENT_TOOL_START':
      case 'AGENT_TOOL_RESULT':
      case 'AGENT_TEXT_DELTA':
        applyAgentStreamEvent(state, payload)
        break
      case 'ARTIFACT_CREATED':
        callbacks.onArtifactCreated?.(payload.artifact as SessionArtifactItem)
        break
      case 'AGENT_RUN_COMPLETED':
        applyAgentStreamEvent(state, payload)
        callbacks.onAgentCompleted?.(payload.message as SessionMessageItem)
        break
      case 'AGENT_RUN_FAILED':
        applyAgentStreamEvent(state, payload)
        callbacks.onAgentFailed?.(String(payload.code ?? 'AI_ERROR'), String(payload.message ?? '智能体调用失败'))
        break
      case 'WB_STROKE_COMMITTED':
      case 'WB_STROKE_UNDONE':
      case 'WB_CANVAS_CLEARED':
      case 'WB_BACKGROUND_UPDATED':
        state.whiteboard = applyWhiteboardMessage(state.whiteboard, payload as any)
        break
      case 'COLLAB_CLOSED':
        state.whiteboard = applyWhiteboardMessage(state.whiteboard, {
          type: 'COLLAB_CLOSED',
          reason: String(payload.reason ?? 'OWNER_CLOSED')
        })
        callbacks.onCollabClosed?.(String(payload.reason ?? 'OWNER_CLOSED'))
        break
      case 'CREDITS_UPDATED':
        if (typeof payload.remainingCredits === 'number') {
          auth.updateCredits(payload.remainingCredits)
        }
        break
      case 'ERROR':
        callbacks.onError?.(String(payload.code ?? 'ERROR'), String(payload.message ?? '操作失败'))
        break
    }
  }

  function disconnect() {
    if (socket) {
      socket.onclose = null
      socket.close()
      socket = null
    }
    state.connected = false
    activeSessionId.value = null
  }

  function sendJson(payload: unknown): boolean {
    if (!socket || socket.readyState !== WebSocket.OPEN) {
      callbacks.onError?.('NOT_CONNECTED', '实时连接尚未建立，请稍后重试')
      return false
    }
    socket.send(JSON.stringify(payload))
    return true
  }

  function sendChatMessage(params: {
    content: string
    mentionAi: boolean
    attachmentKeys?: string[]
    whiteboardSnapshotKey?: string | null
    styleTemplateId?: number | null
  }): boolean {
    return sendJson({
      type: 'CHAT_SEND',
      clientMessageId:
        typeof crypto !== 'undefined' && 'randomUUID' in crypto
          ? crypto.randomUUID()
          : `${Date.now()}-${Math.random()}`,
      content: params.content,
      mentionAi: params.mentionAi,
      attachmentKeys: params.attachmentKeys ?? [],
      whiteboardSnapshotKey: params.whiteboardSnapshotKey ?? null,
      styleTemplateId: params.styleTemplateId ?? null
    })
  }

  function sendStroke(tool: 'PEN' | 'ERASER', color: string, lineWidth: number, points: WsPoint[]) {
    sendJson({
      type: 'WB_STROKE_DRAW',
      clientStrokeId:
        typeof crypto !== 'undefined' && 'randomUUID' in crypto
          ? crypto.randomUUID()
          : `${Date.now()}-${Math.random()}`,
      tool,
      color,
      lineWidth,
      points
    })
  }

  function sendUndo() {
    sendJson({ type: 'WB_STROKE_UNDO' })
  }

  function sendClear() {
    sendJson({ type: 'WB_CANVAS_CLEAR' })
  }

  function sendSetBackground(imageUrl: string | null) {
    sendJson({ type: 'WB_SET_BACKGROUND', imageUrl })
  }

  onBeforeUnmount(disconnect)

  return {
    state,
    activeSessionId,
    connect,
    disconnect,
    sendChatMessage,
    sendStroke,
    sendUndo,
    sendClear,
    sendSetBackground
  }
}

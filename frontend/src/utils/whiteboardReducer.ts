export interface WsPoint {
  x: number
  y: number
}

export interface WsStroke {
  seq: number
  authorUserId: number
  clientStrokeId?: string
  tool: 'PEN' | 'ERASER'
  color: string
  lineWidth: number
  points: WsPoint[]
}

export interface WsParticipant {
  userId: number
  nickname: string
  isOwner?: boolean
}

export interface WhiteboardState {
  seq: number
  backgroundUrl: string | null
  strokes: WsStroke[]
  participants: WsParticipant[]
  closedReason: string | null
}

export type WhiteboardServerMessage =
  | {
      type: 'WB_STATE_SYNC'
      seq: number
      backgroundUrl: string | null
      participants: WsParticipant[]
      strokes: WsStroke[]
    }
  | {
      type: 'WB_STROKE_COMMITTED'
      seq: number
      authorUserId: number
      clientStrokeId?: string
      tool: 'PEN' | 'ERASER'
      color: string
      lineWidth: number
      points: WsPoint[]
    }
  | {
      type: 'WB_STROKE_UNDONE'
      seq: number
      removedSeq: number
      actorUserId: number
    }
  | {
      type: 'WB_CANVAS_CLEARED'
      seq: number
      actorUserId: number
    }
  | {
      type: 'WB_BACKGROUND_UPDATED'
      seq: number
      backgroundUrl: string | null
      actorUserId: number
    }
  | {
      type: 'PARTICIPANT_JOINED' | 'PARTICIPANT_LEFT'
      participants: WsParticipant[]
    }
  | {
      type: 'COLLAB_CLOSED'
      reason: string
    }
  | {
      type: 'ERROR'
      code: string
      message: string
    }

export function createInitialWhiteboardState(): WhiteboardState {
  return {
    seq: 0,
    backgroundUrl: null,
    strokes: [],
    participants: [],
    closedReason: null
  }
}

export function applyWhiteboardMessage(
  state: WhiteboardState,
  msg: WhiteboardServerMessage
): WhiteboardState {
  switch (msg.type) {
    case 'WB_STATE_SYNC':
      return {
        seq: msg.seq,
        backgroundUrl: msg.backgroundUrl,
        strokes: [...msg.strokes],
        participants: [...msg.participants],
        closedReason: null
      }
    case 'WB_STROKE_COMMITTED':
      return {
        ...state,
        seq: msg.seq,
        strokes: [
          ...state.strokes,
          {
            seq: msg.seq,
            authorUserId: msg.authorUserId,
            clientStrokeId: msg.clientStrokeId,
            tool: msg.tool,
            color: msg.color,
            lineWidth: msg.lineWidth,
            points: msg.points
          }
        ]
      }
    case 'WB_STROKE_UNDONE':
      return {
        ...state,
        seq: msg.seq,
        strokes: state.strokes.filter((s) => s.seq !== msg.removedSeq)
      }
    case 'WB_CANVAS_CLEARED':
      return {
        ...state,
        seq: msg.seq,
        strokes: []
      }
    case 'WB_BACKGROUND_UPDATED':
      return {
        ...state,
        seq: msg.seq,
        backgroundUrl: msg.backgroundUrl
      }
    case 'PARTICIPANT_JOINED':
    case 'PARTICIPANT_LEFT':
      return {
        ...state,
        participants: [...msg.participants]
      }
    case 'COLLAB_CLOSED':
      return {
        ...state,
        closedReason: msg.reason
      }
    case 'ERROR':
      return state
  }
}

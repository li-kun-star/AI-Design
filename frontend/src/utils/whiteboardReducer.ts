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
}

export interface WhiteboardState {
  seq: number
  strokes: WsStroke[]
  participants: WsParticipant[]
  closedReason: string | null
}

export type WhiteboardServerMessage =
  | {
      type: 'STATE_SYNC'
      roomCode: string
      seq: number
      participants: WsParticipant[]
      strokes: WsStroke[]
    }
  | {
      type: 'STROKE_COMMITTED'
      seq: number
      authorUserId: number
      clientStrokeId?: string
      tool: 'PEN' | 'ERASER'
      color: string
      lineWidth: number
      points: WsPoint[]
    }
  | {
      type: 'STROKE_UNDONE'
      seq: number
      removedSeq: number
      actorUserId: number
    }
  | {
      type: 'CANVAS_CLEARED'
      seq: number
      actorUserId: number
    }
  | {
      type: 'PARTICIPANT_JOINED' | 'PARTICIPANT_LEFT'
      participants: WsParticipant[]
    }
  | {
      type: 'ROOM_CLOSED'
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
    case 'STATE_SYNC':
      return {
        seq: msg.seq,
        strokes: [...msg.strokes],
        participants: [...msg.participants],
        closedReason: null
      }
    case 'STROKE_COMMITTED':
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
    case 'STROKE_UNDONE':
      return {
        ...state,
        seq: msg.seq,
        strokes: state.strokes.filter((s) => s.seq !== msg.removedSeq)
      }
    case 'CANVAS_CLEARED':
      return {
        ...state,
        seq: msg.seq,
        strokes: []
      }
    case 'PARTICIPANT_JOINED':
    case 'PARTICIPANT_LEFT':
      return {
        ...state,
        participants: [...msg.participants]
      }
    case 'ROOM_CLOSED':
      return {
        ...state,
        closedReason: msg.reason
      }
    case 'ERROR':
      return state
  }
}

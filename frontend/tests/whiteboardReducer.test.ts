import { describe, expect, it } from 'vitest'
import {
  applyWhiteboardMessage,
  createInitialWhiteboardState,
  type WhiteboardState,
  type WsStroke
} from '@/utils/whiteboardReducer'

function stroke(seq: number, authorUserId = 1): WsStroke {
  return {
    seq,
    authorUserId,
    tool: 'PEN',
    color: '#000000',
    lineWidth: 2,
    points: [
      { x: 0, y: 0 },
      { x: 10, y: 10 }
    ]
  }
}

describe('whiteboard state reducer', () => {
  it('starts with an empty canvas', () => {
    expect(createInitialWhiteboardState()).toEqual({
      seq: 0,
      strokes: [],
      participants: [],
      closedReason: null
    })
  })

  it('restores the full stroke sequence on STATE_SYNC after reconnect', () => {
    const state = applyWhiteboardMessage(createInitialWhiteboardState(), {
      type: 'STATE_SYNC',
      roomCode: 'ABCD1234',
      seq: 2,
      participants: [{ userId: 1, nickname: 'Alice' }],
      strokes: [stroke(1), stroke(2, 2)]
    })

    expect(state.seq).toBe(2)
    expect(state.strokes.map((item) => item.seq)).toEqual([1, 2])
    expect(state.participants).toHaveLength(1)
    expect(state.closedReason).toBeNull()
  })

  it('appends committed strokes in server sequence order', () => {
    const state = applyWhiteboardMessage(createInitialWhiteboardState(), {
      type: 'STROKE_COMMITTED',
      seq: 1,
      authorUserId: 7,
      clientStrokeId: 'c-1',
      tool: 'ERASER',
      color: '#ffffff',
      lineWidth: 8,
      points: [{ x: 1, y: 2 }]
    })

    expect(state.seq).toBe(1)
    expect(state.strokes).toHaveLength(1)
    expect(state.strokes[0]).toMatchObject({ seq: 1, authorUserId: 7, tool: 'ERASER' })
  })

  it('removes only the undone stroke', () => {
    const initial: WhiteboardState = {
      seq: 2,
      strokes: [stroke(1), stroke(2)],
      participants: [],
      closedReason: null
    }
    const state = applyWhiteboardMessage(initial, {
      type: 'STROKE_UNDONE',
      seq: 3,
      removedSeq: 2,
      actorUserId: 1
    })

    expect(state.seq).toBe(3)
    expect(state.strokes.map((item) => item.seq)).toEqual([1])
  })

  it('clears every stroke on CANVAS_CLEARED', () => {
    const initial: WhiteboardState = {
      seq: 2,
      strokes: [stroke(1), stroke(2)],
      participants: [],
      closedReason: null
    }
    const state = applyWhiteboardMessage(initial, {
      type: 'CANVAS_CLEARED',
      seq: 3,
      actorUserId: 1
    })

    expect(state.strokes).toEqual([])
    expect(state.seq).toBe(3)
  })

  it('records the close reason when the room is closed', () => {
    const state = applyWhiteboardMessage(createInitialWhiteboardState(), {
      type: 'ROOM_CLOSED',
      reason: '房主已关闭房间'
    })

    expect(state.closedReason).toBe('房主已关闭房间')
  })
})

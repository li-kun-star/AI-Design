import { describe, expect, it } from 'vitest'
import {
  applyWhiteboardMessage,
  createInitialWhiteboardState
} from '@/utils/whiteboardReducer'

describe('whiteboardReducer', () => {
  it('syncs initial strokes, participants, and background URL', () => {
    const initial = createInitialWhiteboardState()
    const synced = applyWhiteboardMessage(initial, {
      type: 'WB_STATE_SYNC',
      seq: 3,
      backgroundUrl: '/api/files/generated/v1.png',
      participants: [{ userId: 1, nickname: 'Alice', isOwner: true }],
      strokes: [
        {
          seq: 1,
          authorUserId: 1,
          tool: 'PEN',
          color: '#EF4444',
          lineWidth: 4,
          points: [{ x: 10, y: 20 }]
        }
      ]
    })

    expect(synced.seq).toBe(3)
    expect(synced.backgroundUrl).toBe('/api/files/generated/v1.png')
    expect(synced.strokes).toHaveLength(1)
    expect(synced.participants).toHaveLength(1)
  })

  it('commits, undoes, clears strokes and updates background', () => {
    let state = createInitialWhiteboardState()
    state = applyWhiteboardMessage(state, {
      type: 'WB_STROKE_COMMITTED',
      seq: 1,
      authorUserId: 1,
      tool: 'PEN',
      color: '#1E293B',
      lineWidth: 3,
      points: [{ x: 1, y: 2 }, { x: 3, y: 4 }]
    })
    expect(state.strokes).toHaveLength(1)

    state = applyWhiteboardMessage(state, {
      type: 'WB_BACKGROUND_UPDATED',
      seq: 2,
      backgroundUrl: '/api/files/generated/v2.png',
      actorUserId: 1
    })
    expect(state.backgroundUrl).toBe('/api/files/generated/v2.png')

    state = applyWhiteboardMessage(state, {
      type: 'WB_STROKE_UNDONE',
      seq: 3,
      removedSeq: 1,
      actorUserId: 1
    })
    expect(state.strokes).toHaveLength(0)

    state = applyWhiteboardMessage(state, {
      type: 'WB_CANVAS_CLEARED',
      seq: 4,
      actorUserId: 1
    })
    expect(state.seq).toBe(4)
    expect(state.strokes).toHaveLength(0)
  })
})

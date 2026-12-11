import { onBeforeUnmount, ref } from 'vue'
import { CREATOR_TOKEN_KEY } from '@/api/client'
import {
  applyWhiteboardMessage,
  createInitialWhiteboardState,
  type WhiteboardServerMessage,
  type WhiteboardState,
  type WsPoint
} from '@/utils/whiteboardReducer'

export function useWhiteboardSocket(onError?: (msg: string) => void) {
  const connected = ref(false)
  const state = ref<WhiteboardState>(createInitialWhiteboardState())
  let socket: WebSocket | null = null

  function connect(roomCode: string) {
    disconnect()
    const token = localStorage.getItem(CREATOR_TOKEN_KEY)
    if (!token) {
      onError?.('请先登录后加入白板房间')
      return
    }
    const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
    const url = `${protocol}//${window.location.host}/ws/whiteboard/${encodeURIComponent(roomCode)}?token=${encodeURIComponent(token)}`

    socket = new WebSocket(url)
    socket.onopen = () => {
      connected.value = true
    }
    socket.onmessage = (event) => {
      try {
        const msg = JSON.parse(event.data) as WhiteboardServerMessage
        if (msg.type === 'ERROR') {
          onError?.(msg.message)
          return
        }
        state.value = applyWhiteboardMessage(state.value, msg)
      } catch {
        // Ignore malformed server payload
      }
    }
    socket.onclose = (event) => {
      connected.value = false
      if (event.code === 4009) {
        onError?.('房间人数已满')
      } else if (event.code === 4004) {
        onError?.('房间已关闭或不存在')
      } else if (event.code === 4001) {
        onError?.('登录状态失效或账号已被禁用')
      }
    }
    socket.onerror = () => {
      onError?.('白板 WebSocket 连接异常')
    }
  }

  function sendStroke(tool: 'PEN' | 'ERASER', color: string, lineWidth: number, points: WsPoint[]) {
    if (!socket || socket.readyState !== WebSocket.OPEN || points.length === 0) return
    socket.send(
      JSON.stringify({
        type: 'STROKE_DRAW',
        clientStrokeId: crypto.randomUUID ? crypto.randomUUID() : String(Date.now()),
        tool,
        color,
        lineWidth,
        points
      })
    )
  }

  function sendUndo() {
    if (!socket || socket.readyState !== WebSocket.OPEN) return
    socket.send(JSON.stringify({ type: 'STROKE_UNDO' }))
  }

  function sendClear() {
    if (!socket || socket.readyState !== WebSocket.OPEN) return
    socket.send(JSON.stringify({ type: 'CANVAS_CLEAR' }))
  }

  function disconnect() {
    if (socket) {
      socket.close()
      socket = null
    }
    connected.value = false
  }

  onBeforeUnmount(disconnect)

  return {
    connected,
    state,
    connect,
    disconnect,
    sendStroke,
    sendUndo,
    sendClear
  }
}

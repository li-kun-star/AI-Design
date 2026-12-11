<template>
  <div class="whiteboard-page">
    <el-card shadow="never" class="room-bar">
      <div v-if="!activeRoom" class="room-lobby">
        <div class="lobby-block">
          <h3>创建实时协作白板房间</h3>
          <div class="inline-row">
            <span>人数上限</span>
            <el-input-number v-model="maxParticipants" :min="2" :max="6" />
            <el-button type="primary" :loading="busy" @click="handleCreateRoom">创建房间</el-button>
          </div>
        </div>

        <el-divider direction="vertical" class="hidden-xs-only" />

        <div class="lobby-block">
          <h3>输入房间码加入协作</h3>
          <div class="inline-row">
            <el-input v-model="joinCodeInput" placeholder="8位房间码，如 AB12CD34" maxlength="12" style="width: 220px" />
            <el-button type="success" :loading="busy" @click="handleJoinByCode">加入房间</el-button>
          </div>
        </div>
      </div>

      <div v-else class="active-room-header">
        <div class="room-meta">
          <el-tag type="success" effect="dark">{{ connected ? '已实时连接' : '连接中断' }}</el-tag>
          <span>房间码：<strong>{{ activeRoom.roomCode }}</strong></span>
          <el-button size="small" @click="copyInviteLink">复制邀请链接</el-button>
          <span class="participants-badge">
            在线成员 ({{ state.participants.length }}/{{ activeRoom.maxParticipants }})：
            <el-tag v-for="p in state.participants" :key="p.userId" size="small" style="margin-left: 4px">
              {{ p.nickname }}
            </el-tag>
          </span>
        </div>

        <div class="room-actions">
          <el-button type="primary" size="small" @click="saveModalOpen = true">保存白板快照</el-button>
          <el-button size="small" @click="handleLeaveRoom">离开房间</el-button>
          <el-button size="small" type="danger" plain @click="handleCloseRoom">关闭房间</el-button>
        </div>
      </div>
    </el-card>

    <el-alert
      v-if="state.closedReason"
      type="warning"
      :title="`白板房间已关闭 (${state.closedReason})`"
      show-icon
      style="margin-bottom: 16px"
    />

    <el-card v-if="activeRoom" shadow="never">
      <WhiteboardCanvas
        ref="canvasCompRef"
        :strokes="state.strokes"
        @commit-stroke="onCommitStroke"
        @undo="sendUndo"
        @clear="sendClear"
      />
    </el-card>

    <el-dialog v-model="saveModalOpen" title="保存白板快照到我的作品" width="420px">
      <el-form label-position="top">
        <el-form-item label="作品标题">
          <el-input v-model="snapshotTitle" maxlength="100" placeholder="请输入白板作品标题" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="saveModalOpen = false">取消</el-button>
        <el-button type="primary" :loading="savingSnapshot" @click="handleSaveSnapshot">保存作品</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  closeWhiteboardRoom,
  createWhiteboardRoom,
  fetchWhiteboardRoom,
  saveWhiteboardSnapshot
} from '@/api/whiteboard'
import { extractErrorMessage } from '@/api/client'
import { useWhiteboardSocket } from '@/composables/useWhiteboardSocket'
import WhiteboardCanvas from '@/components/WhiteboardCanvas.vue'
import type { WhiteboardRoom } from '@/types/api'
import type { WsPoint } from '@/utils/whiteboardReducer'

const route = useRoute()
const router = useRouter()

const maxParticipants = ref(6)
const joinCodeInput = ref('')
const activeRoom = ref<WhiteboardRoom | null>(null)
const busy = ref(false)

const saveModalOpen = ref(false)
const snapshotTitle = ref('团队共创白板')
const savingSnapshot = ref(false)
const canvasCompRef = ref<InstanceType<typeof WhiteboardCanvas> | null>(null)

const { connected, state, connect, disconnect, sendStroke, sendUndo, sendClear } = useWhiteboardSocket(
  (msg) => ElMessage.error(msg)
)

onMounted(async () => {
  const roomQuery = typeof route.query.room === 'string' ? route.query.room.trim().toUpperCase() : ''
  if (roomQuery) {
    joinCodeInput.value = roomQuery
    await joinRoom(roomQuery)
  }
})

async function handleCreateRoom() {
  busy.value = true
  try {
    const room = await createWhiteboardRoom(maxParticipants.value)
    activeRoom.value = room
    router.replace({ query: { room: room.roomCode } })
    connect(room.roomCode)
    ElMessage.success(`房间 ${room.roomCode} 创建成功`)
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '创建房间失败'))
  } finally {
    busy.value = false
  }
}

async function handleJoinByCode() {
  const code = joinCodeInput.value.trim().toUpperCase()
  if (!code) {
    ElMessage.warning('请输入房间码')
    return
  }
  await joinRoom(code)
}

async function joinRoom(roomCode: string) {
  busy.value = true
  try {
    const room = await fetchWhiteboardRoom(roomCode)
    if (room.status !== 'ACTIVE') {
      ElMessage.error('该房间已关闭')
      return
    }
    activeRoom.value = room
    router.replace({ query: { room: room.roomCode } })
    connect(room.roomCode)
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '加入房间失败'))
  } finally {
    busy.value = false
  }
}

function onCommitStroke(payload: { tool: 'PEN' | 'ERASER'; color: string; lineWidth: number; points: WsPoint[] }) {
  sendStroke(payload.tool, payload.color, payload.lineWidth, payload.points)
}

async function copyInviteLink() {
  if (!activeRoom.value) return
  const fullUrl = `${window.location.origin}/whiteboard?room=${activeRoom.value.roomCode}`
  try {
    await navigator.clipboard.writeText(fullUrl)
    ElMessage.success('邀请链接已复制')
  } catch {
    ElMessage.info(`房间码: ${activeRoom.value.roomCode}`)
  }
}

async function handleSaveSnapshot() {
  if (!activeRoom.value || !canvasCompRef.value) return
  const title = snapshotTitle.value.trim()
  if (!title) {
    ElMessage.warning('请输入作品标题')
    return
  }
  savingSnapshot.value = true
  try {
    const blob = await canvasCompRef.value.exportPngBlob()
    if (!blob) {
      ElMessage.error('导出画布图像失败')
      return
    }
    await saveWhiteboardSnapshot(activeRoom.value.roomCode, blob, title)
    ElMessage.success('白板快照已保存至我的作品')
    saveModalOpen.value = false
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '保存快照失败'))
  } finally {
    savingSnapshot.value = false
  }
}

function handleLeaveRoom() {
  disconnect()
  activeRoom.value = null
  router.replace({ query: {} })
}

async function handleCloseRoom() {
  if (!activeRoom.value) return
  try {
    await closeWhiteboardRoom(activeRoom.value.roomCode)
    disconnect()
    activeRoom.value = null
    router.replace({ query: {} })
    ElMessage.success('房间已关闭')
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '关闭房间失败'))
  }
}
</script>

<style scoped>
.room-bar {
  margin-bottom: 16px;
}
.room-lobby {
  display: flex;
  flex-wrap: wrap;
  gap: 24px;
  align-items: center;
}
.lobby-block h3 {
  margin: 0 0 10px;
  font-size: 15px;
}
.inline-row {
  display: flex;
  align-items: center;
  gap: 10px;
}
.active-room-header {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}
.room-meta,
.room-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}
.participants-badge {
  font-size: 13px;
  color: #475569;
}
</style>

<template>
  <div class="whiteboard-page">
    <div class="apple-page-header">
      <div>
        <h1 class="apple-page-title">协作白板</h1>
        <p class="apple-page-desc">实时多人共创草图与构思，灵感落笔即同步，支持随时保存高清白板快照。</p>
      </div>
    </div>

    <el-alert
      v-if="state.closedReason"
      type="warning"
      :title="`白板房间已关闭 (${state.closedReason})`"
      show-icon
      class="closed-alert"
    />

    <!-- Lobby View -->
    <div v-if="!activeRoom" class="lobby-grid">
      <div class="apple-card">
        <div class="apple-card-header">
          <div>
            <h2 class="apple-card-title">创建协作房间</h2>
            <p class="apple-card-subtitle">发起一个新的实时白板空间并生成 8 位邀请码</p>
          </div>
        </div>

        <div class="lobby-field">
          <div class="field-label">
            <span>人数上限</span>
            <span class="field-hint">支持 2–6 位创作者同时在线</span>
          </div>
          <div class="lobby-control-row">
            <div class="stepper">
              <button type="button" :disabled="maxParticipants <= 2" @click="stepParticipants(-1)">−</button>
              <span class="tabular">{{ maxParticipants }}</span>
              <button type="button" :disabled="maxParticipants >= 6" @click="stepParticipants(1)">+</button>
            </div>
            <el-button type="primary" :loading="busy" @click="handleCreateRoom">创建并进入房间</el-button>
          </div>
        </div>
      </div>

      <div class="apple-card">
        <div class="apple-card-header">
          <div>
            <h2 class="apple-card-title">加入已有房间</h2>
            <p class="apple-card-subtitle">输入队友分享的 8 位房间码立即加入共创</p>
          </div>
        </div>

        <div class="lobby-field">
          <div class="field-label"><span>房间码</span></div>
          <div class="join-row">
            <el-input
              v-model="joinCodeInput"
              placeholder="8 位房间码，如 AB12CD34"
              maxlength="12"
              class="code-input"
              @keyup.enter="handleJoinByCode"
            />
            <el-button type="primary" :loading="busy" class="dark-join-btn" @click="handleJoinByCode">
              加入房间
            </el-button>
          </div>
        </div>
      </div>
    </div>

    <!-- Active Freeform Canvas Room -->
    <div v-else class="board-container">
      <div class="board-header">
        <div class="room-meta">
          <span class="apple-pill" :class="connected ? 'apple-pill-green' : 'apple-pill-red'">
            <span class="status-dot" :class="connected ? 'dot-green' : 'dot-red'" />
            {{ connected ? '已实时连接' : '连接中断' }}
          </span>

          <div class="room-code-capsule">
            <span class="code-label">房间码</span>
            <strong class="tabular code-value">{{ activeRoom.roomCode }}</strong>
            <button type="button" class="apple-btn apple-btn-xs apple-btn-outline" @click="copyInviteLink">
              复制邀请链接
            </button>
          </div>

          <div class="participants-group">
            <div v-if="state.participants.length > 0" class="avatar-stack">
              <span
                v-for="(p, idx) in state.participants"
                :key="p.userId"
                :style="{ backgroundColor: avatarPalette[idx % avatarPalette.length] }"
                :title="p.nickname"
              >
                {{ (p.nickname || '协').slice(0, 1) }}
              </span>
            </div>
            <span class="participants-text tabular">
              在线 {{ state.participants.length }}/{{ activeRoom.maxParticipants }} 人
            </span>
          </div>
        </div>

        <div class="room-actions">
          <button type="button" class="apple-btn apple-btn-sm apple-btn-primary" @click="saveModalOpen = true">
            保存白板快照
          </button>
          <button type="button" class="apple-btn apple-btn-sm apple-btn-secondary" @click="handleLeaveRoom">
            离开房间
          </button>
          <button type="button" class="apple-btn apple-btn-sm apple-btn-danger-soft" @click="handleCloseRoom">
            关闭房间
          </button>
        </div>
      </div>

      <WhiteboardCanvas
        ref="canvasCompRef"
        :strokes="state.strokes"
        @commit-stroke="onCommitStroke"
        @undo="sendUndo"
        @clear="sendClear"
      />
    </div>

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

const avatarPalette = ['#1D1D1F', '#0071E3', '#5856D6', '#34C759', '#FF9500', '#AF52DE']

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

function stepParticipants(delta: number) {
  maxParticipants.value = Math.max(2, Math.min(6, maxParticipants.value + delta))
}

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
.closed-alert {
  margin-bottom: 18px;
}

.lobby-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 20px;
}

.lobby-field {
  margin-top: 4px;
}

.field-label {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-primary);
  margin-bottom: 10px;
}

.field-hint {
  font-size: 12px;
  font-weight: 400;
  color: var(--ink-tertiary);
}

.lobby-control-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.stepper {
  display: inline-flex;
  align-items: center;
  background: var(--bg-surface-secondary);
  border-radius: 10px;
  padding: 3px;
  gap: 4px;
}

.stepper button {
  width: 32px;
  height: 32px;
  border: none;
  border-radius: 7px;
  background: var(--bg-surface);
  color: var(--ink-primary);
  font-size: 16px;
  font-weight: 500;
  cursor: pointer;
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.06);
}

.stepper button:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.stepper span {
  min-width: 36px;
  text-align: center;
  font-size: 14px;
  font-weight: 600;
}

.join-row {
  display: flex;
  gap: 10px;
}

.code-input :deep(.el-input__inner) {
  text-transform: uppercase;
  letter-spacing: 0.08em;
  font-weight: 600;
}

.dark-join-btn {
  background-color: var(--ink-primary) !important;
  border-color: var(--ink-primary) !important;
}

.dark-join-btn:hover {
  background-color: #2c2c2e !important;
  border-color: #2c2c2e !important;
}

.board-container {
  background: var(--bg-surface);
  border-radius: var(--radius-xl);
  box-shadow: var(--shadow-card);
  overflow: hidden;
}

.board-header {
  padding: 14px 20px;
  border-bottom: 1px solid var(--border-hairline);
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  background: var(--bg-glass-strong);
}

.room-meta,
.room-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.room-code-capsule {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  background: var(--bg-surface-secondary);
  padding: 4px 6px 4px 12px;
  border-radius: var(--radius-pill);
  font-size: 13px;
}

.code-label {
  color: var(--ink-secondary);
}

.code-value {
  letter-spacing: 0.06em;
  color: var(--ink-primary);
}

.participants-group {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.avatar-stack {
  display: inline-flex;
  align-items: center;
}

.avatar-stack span {
  width: 26px;
  height: 26px;
  border-radius: 50%;
  border: 2px solid #ffffff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 11px;
  font-weight: 600;
  color: #ffffff;
  margin-left: -7px;
}

.avatar-stack span:first-child {
  margin-left: 0;
}

.participants-text {
  font-size: 12.5px;
  color: var(--ink-secondary);
}

@media (max-width: 820px) {
  .lobby-grid {
    grid-template-columns: 1fr;
  }
}
</style>

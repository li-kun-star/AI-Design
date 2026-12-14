<template>
  <div class="workspace-page" v-loading="loadingSession">
    <!-- Top Workspace Bar -->
    <div class="apple-card workspace-bar">
      <div class="bar-left">
        <button type="button" class="apple-btn apple-btn-xs apple-btn-secondary" @click="sidebarOpen = true">
          历史会话 ({{ sessions.length }})
        </button>
        <span class="session-name">{{ currentSession?.title || 'AI 创意工作台' }}</span>

        <div v-if="currentSession && isOwner" class="apple-segmented">
          <button
            v-for="opt in presetOptions"
            :key="opt.value"
            type="button"
            :class="{ active: currentSession.preset === opt.value }"
            @click="handlePresetChange(opt.value)"
          >
            {{ opt.label }}
          </button>
        </div>
        <span v-else-if="currentSession" class="apple-pill apple-pill-neutral">
          {{ presetLabel(currentSession.preset) }}
        </span>

        <span class="apple-pill" :class="wsState.connected ? 'apple-pill-green' : 'apple-pill-amber'">
          <span class="status-dot" :class="wsState.connected ? 'dot-green' : 'dot-amber'" />
          {{ wsState.connected ? '已实时连接' : '连接中' }}
        </span>
      </div>

      <div class="bar-right">
        <template v-if="!wsState.collabEnabled">
          <button
            v-if="isOwner"
            type="button"
            class="apple-btn apple-btn-sm apple-btn-tinted"
            @click="enableCollabOpen = true"
          >
            开启协作
          </button>
          <button type="button" class="apple-btn apple-btn-sm apple-btn-outline" @click="joinDialogOpen = true">
            加入房间
          </button>
        </template>
        <template v-else>
          <span class="apple-pill apple-pill-blue tabular">房间码 {{ wsState.roomCode }}</span>
          <button type="button" class="apple-btn apple-btn-xs apple-btn-secondary" @click="copyInviteLink">
            复制邀请链接
          </button>
          <span class="participants-inline tabular">
            在线 {{ wsState.participants.length }}/{{ wsState.maxParticipants }}：
            <span v-for="p in wsState.participants" :key="p.userId" class="apple-pill apple-pill-neutral">
              {{ p.nickname }}
            </span>
          </span>
          <button
            v-if="isOwner"
            type="button"
            class="apple-btn apple-btn-xs apple-btn-danger-soft"
            @click="handleCloseCollab"
          >
            关闭协作
          </button>
          <button v-else type="button" class="apple-btn apple-btn-xs apple-btn-outline" @click="handleLeaveRoom">
            离开房间
          </button>
        </template>
      </div>
    </div>

    <!-- Main Split Workspace -->
    <div class="workspace-grid">
      <section class="apple-card pane-card chat-pane-card">
        <div class="apple-card-header pane-header">
          <div>
            <h2 class="apple-card-title">
              {{ wsState.collabEnabled ? '群聊协作与 @AI 智能体' : '多轮 AI 创意对话' }}
            </h2>
            <p class="apple-card-subtitle">
              {{
                wsState.collabEnabled
                  ? '普通讨论实时同步，提及 @AI 后唤醒智能体依次响应'
                  : '与多模态智能体探讨方案、生图改图或沉淀文案'
              }}
            </p>
          </div>
          <span class="apple-pill apple-pill-neutral tabular">Token 折算 · 生图 +2 点</span>
        </div>

        <WorkspaceChatPanel
          :messages="messages"
          :streaming-run="wsState.streamingRun"
          :current-user-id="auth.user?.id ?? 0"
          :collab-enabled="wsState.collabEnabled"
          :connected="wsState.connected"
          :agent-running="wsState.agentRunning"
          :pending-queue-size="wsState.pendingQueueSize"
          :max-queue-size="wsState.maxQueueSize"
          :styles="styles"
          :pending-attachments="pendingAttachments"
          :whiteboard-has-content="whiteboardHasContent"
          :uploading="uploadingAttachment"
          :sending="sendingMessage"
          :initial-draft="inspirationDraft"
          :initial-style-id="inspirationStyleId"
          @upload-file="handleUploadAttachment"
          @remove-attachment="removePendingAttachment"
          @send="handleSendMessage"
        />
      </section>

      <section class="apple-card pane-card right-pane-card">
        <div class="right-pane-header">
          <div class="apple-segmented">
            <button
              type="button"
              :class="{ active: rightTab === 'artifacts' }"
              @click="switchRightTab('artifacts')"
            >
              成品与版本 ({{ artifacts.length }})
              <span v-if="hasUnreadArtifact" class="unread-dot" />
            </button>
            <button
              type="button"
              :class="{ active: rightTab === 'whiteboard' }"
              @click="switchRightTab('whiteboard')"
            >
              协作白板（可选上下文）
            </button>
          </div>
        </div>

        <WorkspaceArtifactPanel
          v-if="rightTab === 'artifacts' && currentSession"
          :session-id="currentSession.id"
          :artifacts="artifacts"
          @load-to-whiteboard="handleLoadArtifactToWhiteboard"
          @set-as-reference="handleSetArtifactAsReference"
          @artifact-updated="handleArtifactUpdated"
        />

        <WhiteboardCanvas
          v-show="rightTab === 'whiteboard'"
          ref="whiteboardRef"
          :strokes="wsState.whiteboard.strokes"
          :background-url="wsState.whiteboard.backgroundUrl"
          @commit-stroke="onCommitStroke"
          @undo="sendUndo"
          @clear="sendClear"
          @clear-background="sendSetBackground(null)"
          @save-snapshot="snapshotDialogOpen = true"
        />
      </section>
    </div>

    <!-- History Sessions Drawer -->
    <SessionSidebarDrawer
      v-model="sidebarOpen"
      :sessions="sessions"
      :active-session-id="currentSession?.id ?? null"
      @create="handleCreateSession"
      @select="handleSelectSession"
      @rename="handleRenameSession"
      @delete="handleDeleteSession"
    />

    <!-- Enable Collaboration Dialog -->
    <el-dialog v-model="enableCollabOpen" title="开启多人实时协作" width="400px">
      <el-form label-position="top">
        <el-form-item label="房间人数上限（2-6 人）">
          <el-input-number v-model="collabMaxParticipants" :min="2" :max="6" />
        </el-form-item>
        <p class="dialog-tip">
          开启后当前对话、历史版本与白板将原地升级为多人房间；协作成员普通聊天不消耗点数，仅 @AI 时调用智能体并扣除发起者点数。
        </p>
      </el-form>
      <template #footer>
        <el-button @click="enableCollabOpen = false">取消</el-button>
        <el-button type="primary" :loading="collabBusy" @click="confirmEnableCollab">生成房间码</el-button>
      </template>
    </el-dialog>

    <!-- Join Room Dialog -->
    <el-dialog v-model="joinDialogOpen" title="输入房间码加入协作" width="400px">
      <el-input
        v-model="joinCodeInput"
        maxlength="12"
        placeholder="输入 8 位房间码，例如 AB12CD34"
        @keyup.enter="confirmJoinRoom"
      />
      <template #footer>
        <el-button @click="joinDialogOpen = false">取消</el-button>
        <el-button type="primary" :loading="collabBusy" @click="confirmJoinRoom">加入协作</el-button>
      </template>
    </el-dialog>

    <!-- Save Whiteboard Snapshot Dialog -->
    <el-dialog v-model="snapshotDialogOpen" title="保存白板快照到我的作品" width="400px">
      <el-input v-model="snapshotTitle" maxlength="100" show-word-limit placeholder="请输入白板作品标题" />
      <template #footer>
        <el-button @click="snapshotDialogOpen = false">取消</el-button>
        <el-button type="primary" :loading="savingSnapshot" @click="confirmSaveSnapshot">确认保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { fetchEnabledStyles } from '@/api/studio'
import {
  closeSessionCollab,
  createSession,
  deleteSession,
  enableSessionCollab,
  getSessionDetail,
  joinSessionByRoomCode,
  listSessions,
  registerArtifactReference,
  saveWhiteboardSnapshotWork,
  updateSession,
  uploadSessionAttachment
} from '@/api/workspace'
import { extractErrorMessage } from '@/api/client'
import { useCreatorAuthStore } from '@/stores/creatorAuth'
import { useWorkspaceSocket } from '@/composables/useWorkspaceSocket'
import SessionSidebarDrawer from '@/components/SessionSidebarDrawer.vue'
import WorkspaceChatPanel from '@/components/WorkspaceChatPanel.vue'
import WorkspaceArtifactPanel from '@/components/WorkspaceArtifactPanel.vue'
import WhiteboardCanvas from '@/components/WhiteboardCanvas.vue'
import type {
  CreativeSessionSummary,
  SessionArtifactItem,
  SessionAttachmentItem,
  SessionMessageItem,
  SessionPreset,
  StyleTemplate
} from '@/types/api'
import type { WsPoint } from '@/utils/whiteboardReducer'

const presetOptions: Array<{ value: SessionPreset; label: string }> = [
  { value: 'GENERAL', label: '自由共创' },
  { value: 'IMAGE', label: '视觉出图' },
  { value: 'COPYWRITING', label: '文案策划' }
]

const route = useRoute()
const router = useRouter()
const auth = useCreatorAuthStore()

const styles = ref<StyleTemplate[]>([])
const sessions = ref<CreativeSessionSummary[]>([])
const currentSession = ref<CreativeSessionSummary | null>(null)
const messages = ref<SessionMessageItem[]>([])
const artifacts = ref<SessionArtifactItem[]>([])
const pendingAttachments = ref<SessionAttachmentItem[]>([])

const loadingSession = ref(false)
const uploadingAttachment = ref(false)
const sendingMessage = ref(false)
const sidebarOpen = ref(false)
const rightTab = ref<'artifacts' | 'whiteboard'>('artifacts')
const hasUnreadArtifact = ref(false)

const enableCollabOpen = ref(false)
const collabMaxParticipants = ref(6)
const joinDialogOpen = ref(false)
const joinCodeInput = ref('')
const collabBusy = ref(false)

const snapshotDialogOpen = ref(false)
const snapshotTitle = ref('团队共创白板')
const savingSnapshot = ref(false)
const whiteboardRef = ref<InstanceType<typeof WhiteboardCanvas> | null>(null)

const inspirationDraft = ref('')
const inspirationStyleId = ref<number | null>(null)

const isOwner = computed(
  () => currentSession.value != null && auth.user != null && currentSession.value.ownerUserId === auth.user.id
)

const {
  state: wsState,
  connect,
  disconnect,
  sendChatMessage,
  sendStroke,
  sendUndo,
  sendClear,
  sendSetBackground
} = useWorkspaceSocket({
  onChatMessage(msg) {
    if (!messages.value.some((m) => m.id === msg.id)) {
      messages.value.push(msg)
    }
  },
  onArtifactCreated(artifact) {
    if (!artifacts.value.some((a) => a.id === artifact.id)) {
      artifacts.value.unshift(artifact)
      if (rightTab.value !== 'artifacts') {
        hasUnreadArtifact.value = true
      }
      refreshSessionsList()
    }
  },
  onAgentCompleted(assistantMsg) {
    if (!messages.value.some((m) => m.id === assistantMsg.id)) {
      messages.value.push(assistantMsg)
    }
  },
  onAgentFailed(code, message) {
    if (code === 'INSUFFICIENT_CREDITS') {
      ElMessageBox.confirm(`${message}，是否前往额度充值页？`, '点数不足', {
        confirmButtonText: '去充值',
        cancelButtonText: '取消',
        type: 'warning'
      })
        .then(() => router.push('/recharge'))
        .catch(() => {})
    } else {
      ElMessage.error(message)
    }
  },
  onCollabClosed(reason) {
    ElMessage.warning(reason === 'SESSION_DELETED' ? '房主已删除该会话' : '房主已关闭多人协作')
    disconnect()
    router.replace({ query: {} })
    bootstrapWorkspace()
  },
  onCollabStateChanged(payload) {
    if (currentSession.value) {
      currentSession.value = {
        ...currentSession.value,
        collabEnabled: payload.collabEnabled,
        collabStatus: payload.collabStatus,
        roomCode: payload.roomCode,
        maxParticipants: payload.maxParticipants
      }
    }
  },
  onError(code, message) {
    if (code === 'INSUFFICIENT_CREDITS') {
      ElMessageBox.confirm(`${message}，是否前往额度充值页？`, '点数不足', {
        confirmButtonText: '去充值',
        cancelButtonText: '取消',
        type: 'warning'
      })
        .then(() => router.push('/recharge'))
        .catch(() => {})
    } else {
      ElMessage.error(message)
    }
  }
})

const whiteboardHasContent = computed(
  () => wsState.whiteboard.strokes.length > 0 || Boolean(wsState.whiteboard.backgroundUrl)
)

onMounted(async () => {
  try {
    styles.value = await fetchEnabledStyles()
  } catch {
    // Non-blocking
  }
  await bootstrapWorkspace()
})

async function bootstrapWorkspace() {
  loadingSession.value = true
  try {
    await refreshSessionsList()
    const roomQuery = typeof route.query.room === 'string' ? route.query.room.trim().toUpperCase() : ''
    if (roomQuery) {
      await joinRoomByCode(roomQuery)
      return
    }

    const inspirePrompt = typeof route.query.inspirePrompt === 'string' ? route.query.inspirePrompt.trim() : ''
    const inspireStyleRaw = typeof route.query.inspireStyleId === 'string' ? Number(route.query.inspireStyleId) : NaN
    const inspirePresetRaw = typeof route.query.inspirePreset === 'string' ? route.query.inspirePreset : ''

    if (inspirePrompt || !Number.isNaN(inspireStyleRaw)) {
      const preset: SessionPreset =
        inspirePresetRaw === 'IMAGE' || inspirePresetRaw === 'COPYWRITING' ? inspirePresetRaw : 'GENERAL'
      const created = await createSession({ title: '灵感同款创作', preset })
      sessions.value.unshift(created)
      await openSession(created.id)
      inspirationDraft.value = inspirePrompt
      inspirationStyleId.value = Number.isNaN(inspireStyleRaw) ? null : inspireStyleRaw
      router.replace({ query: {} })
      return
    }

    if (sessions.value.length > 0) {
      await openSession(sessions.value[0].id)
    } else {
      const created = await createSession({ title: '我的第一个创意会话', preset: 'GENERAL' })
      sessions.value = [created]
      await openSession(created.id)
    }
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '初始化创意工作台失败'))
  } finally {
    loadingSession.value = false
  }
}

async function refreshSessionsList() {
  try {
    sessions.value = await listSessions()
  } catch {
    // Ignore transient refresh failures
  }
}

async function openSession(sessionId: number) {
  loadingSession.value = true
  try {
    const detail = await getSessionDetail(sessionId)
    currentSession.value = detail.session
    messages.value = detail.messages
    artifacts.value = detail.artifacts
    pendingAttachments.value = []
    hasUnreadArtifact.value = false
    connect(detail.session.id)
    if (detail.session.collabEnabled && detail.session.roomCode) {
      router.replace({ query: { room: detail.session.roomCode } })
    } else {
      router.replace({ query: {} })
    }
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '加载会话失败'))
  } finally {
    loadingSession.value = false
  }
}

async function joinRoomByCode(code: string) {
  collabBusy.value = true
  try {
    const detail = await joinSessionByRoomCode(code)
    currentSession.value = detail.session
    messages.value = detail.messages
    artifacts.value = detail.artifacts
    pendingAttachments.value = []
    hasUnreadArtifact.value = false
    connect(detail.session.id)
    router.replace({ query: { room: detail.session.roomCode ?? code } })
    ElMessage.success(`已加入协作房间 ${code}`)
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '加入协作房间失败'))
  } finally {
    collabBusy.value = false
  }
}

async function handleCreateSession() {
  try {
    const created = await createSession({ title: '未命名创意会话', preset: 'GENERAL' })
    sessions.value.unshift(created)
    sidebarOpen.value = false
    await openSession(created.id)
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '新建会话失败'))
  }
}

async function handleSelectSession(sessionId: number) {
  sidebarOpen.value = false
  if (currentSession.value?.id === sessionId) return
  await openSession(sessionId)
}

async function handleRenameSession(payload: { sessionId: number; title: string }) {
  try {
    const updated = await updateSession(payload.sessionId, { title: payload.title })
    const idx = sessions.value.findIndex((s) => s.id === payload.sessionId)
    if (idx !== -1) sessions.value[idx] = updated
    if (currentSession.value?.id === payload.sessionId) {
      currentSession.value = updated
    }
    ElMessage.success('会话已重命名')
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '重命名失败'))
  }
}

async function handleDeleteSession(sessionId: number) {
  try {
    await ElMessageBox.confirm('确认删除该创意会话及其全部历史对话与草稿版本？', '删除会话', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    })
    await deleteSession(sessionId)
    sessions.value = sessions.value.filter((s) => s.id !== sessionId)
    if (currentSession.value?.id === sessionId) {
      disconnect()
      if (sessions.value.length > 0) {
        await openSession(sessions.value[0].id)
      } else {
        await handleCreateSession()
      }
    }
    ElMessage.success('会话已删除')
  } catch (err) {
    if (err !== 'cancel') {
      ElMessage.error(extractErrorMessage(err, '删除会话失败'))
    }
  }
}

async function handlePresetChange(preset: SessionPreset) {
  if (!currentSession.value || currentSession.value.preset === preset) return
  try {
    const updated = await updateSession(currentSession.value.id, { preset })
    currentSession.value = updated
    ElMessage.success(`已切换为「${presetLabel(preset)}」预设`)
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '切换预设失败'))
  }
}

async function confirmEnableCollab() {
  if (!currentSession.value) return
  collabBusy.value = true
  try {
    const updated = await enableSessionCollab(currentSession.value.id, collabMaxParticipants.value)
    currentSession.value = updated
    enableCollabOpen.value = false
    if (updated.roomCode) {
      router.replace({ query: { room: updated.roomCode } })
    }
    refreshSessionsList()
    ElMessage.success(`已开启多人协作，房间码：${updated.roomCode}`)
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '开启协作失败'))
  } finally {
    collabBusy.value = false
  }
}

async function confirmJoinRoom() {
  const code = joinCodeInput.value.trim().toUpperCase()
  if (!code) {
    ElMessage.warning('请输入房间码')
    return
  }
  joinDialogOpen.value = false
  await joinRoomByCode(code)
}

async function handleCloseCollab() {
  if (!currentSession.value) return
  try {
    await ElMessageBox.confirm('关闭协作后其他成员将断开房间连接，你仍可保留完整会话与版本继续单人使用。', '关闭协作', {
      type: 'warning',
      confirmButtonText: '确认关闭',
      cancelButtonText: '取消'
    })
    const updated = await closeSessionCollab(currentSession.value.id)
    currentSession.value = updated
    router.replace({ query: {} })
    refreshSessionsList()
    ElMessage.success('已关闭多人协作，回到单人模式')
  } catch (err) {
    if (err !== 'cancel') {
      ElMessage.error(extractErrorMessage(err, '关闭协作失败'))
    }
  }
}

async function handleLeaveRoom() {
  disconnect()
  router.replace({ query: {} })
  await bootstrapWorkspace()
}

async function copyInviteLink() {
  const code = wsState.roomCode || currentSession.value?.roomCode
  if (!code) return
  const link = `${window.location.origin}/workspace?room=${code}`
  try {
    await navigator.clipboard.writeText(link)
    ElMessage.success('邀请链接已复制')
  } catch {
    ElMessage.info(`房间码：${code}`)
  }
}

async function handleUploadAttachment(file: File) {
  if (!currentSession.value) return
  uploadingAttachment.value = true
  try {
    const att = await uploadSessionAttachment(currentSession.value.id, file, 'UPLOAD')
    pendingAttachments.value.push(att)
    ElMessage.success(`已挂载参考图 ${att.attachmentKey}`)
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '上传参考图失败'))
  } finally {
    uploadingAttachment.value = false
  }
}

function removePendingAttachment(key: string) {
  pendingAttachments.value = pendingAttachments.value.filter((a) => a.attachmentKey !== key)
}

async function handleSendMessage(payload: {
  content: string
  mentionAi: boolean
  styleTemplateId: number | null
  includeWhiteboard: boolean
}) {
  if (!currentSession.value) return
  sendingMessage.value = true
  try {
    let wbSnapshotKey: string | null = null
    if (payload.includeWhiteboard && whiteboardRef.value) {
      const blob = await whiteboardRef.value.exportPngBlob()
      if (blob) {
        const uploadedWb = await uploadSessionAttachment(
          currentSession.value.id,
          blob,
          'WHITEBOARD_SNAPSHOT',
          'whiteboard-snapshot.png'
        )
        wbSnapshotKey = uploadedWb.attachmentKey
      }
    }

    const ok = sendChatMessage({
      content: payload.content,
      mentionAi: payload.mentionAi,
      attachmentKeys: pendingAttachments.value.map((a) => a.attachmentKey),
      whiteboardSnapshotKey: wbSnapshotKey,
      styleTemplateId: payload.styleTemplateId
    })
    if (ok) {
      pendingAttachments.value = []
    }
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '发送消息失败'))
  } finally {
    sendingMessage.value = false
  }
}

function handleLoadArtifactToWhiteboard(artifact: SessionArtifactItem) {
  if (!artifact.imageUrl) return
  sendSetBackground(artifact.imageUrl)
  rightTab.value = 'whiteboard'
  ElMessage.success(`已将 v${artifact.versionNo} 载入白板底图，可直接涂鸦圈画后让 AI 修改`)
}

async function handleSetArtifactAsReference(artifact: SessionArtifactItem) {
  if (!currentSession.value) return
  try {
    const att = await registerArtifactReference(currentSession.value.id, artifact.id)
    if (!pendingAttachments.value.some((a) => a.attachmentKey === att.attachmentKey)) {
      pendingAttachments.value.push(att)
    }
    ElMessage.success(`已将 v${artifact.versionNo} 挂载为参考图 (${att.attachmentKey})`)
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '挂载参考图失败'))
  }
}

function handleArtifactUpdated(updated: SessionArtifactItem) {
  const idx = artifacts.value.findIndex((a) => a.id === updated.id)
  if (idx !== -1) {
    artifacts.value[idx] = updated
  }
}

function onCommitStroke(payload: { tool: 'PEN' | 'ERASER'; color: string; lineWidth: number; points: WsPoint[] }) {
  sendStroke(payload.tool, payload.color, payload.lineWidth, payload.points)
}

async function confirmSaveSnapshot() {
  if (!currentSession.value || !whiteboardRef.value) return
  const title = snapshotTitle.value.trim()
  if (!title) {
    ElMessage.warning('请输入作品标题')
    return
  }
  savingSnapshot.value = true
  try {
    const blob = await whiteboardRef.value.exportPngBlob()
    if (!blob) {
      ElMessage.error('导出白板图像失败')
      return
    }
    await saveWhiteboardSnapshotWork(currentSession.value.id, blob, title)
    snapshotDialogOpen.value = false
    ElMessage.success('白板快照已保存至我的作品')
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '保存快照失败'))
  } finally {
    savingSnapshot.value = false
  }
}

function switchRightTab(tab: 'artifacts' | 'whiteboard') {
  rightTab.value = tab
  if (tab === 'artifacts') {
    hasUnreadArtifact.value = false
  }
}

function presetLabel(preset: SessionPreset): string {
  const map: Record<SessionPreset, string> = {
    GENERAL: '自由共创',
    IMAGE: '视觉出图',
    COPYWRITING: '文案策划'
  }
  return map[preset] ?? preset
}
</script>

<style scoped>
.workspace-bar {
  padding: 14px 20px;
  margin-bottom: 18px;
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.bar-left,
.bar-right {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.session-name {
  font-size: 16px;
  font-weight: 600;
  letter-spacing: -0.015em;
  color: var(--ink-primary);
}

.participants-inline {
  display: inline-flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 5px;
  font-size: 12.5px;
  color: var(--ink-secondary);
}

.workspace-grid {
  display: grid;
  grid-template-columns: 11fr 13fr;
  gap: 18px;
  align-items: stretch;
}

.pane-card {
  padding: 20px 22px;
  display: flex;
  flex-direction: column;
}

.right-pane-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}

.unread-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--ios-red-dot);
  display: inline-block;
}

.dialog-tip {
  margin: 0;
  font-size: 12.5px;
  color: var(--ink-secondary);
  line-height: 1.6;
}

@media (max-width: 1024px) {
  .workspace-grid {
    grid-template-columns: 1fr;
  }
}
</style>

<template>
  <div class="chat-panel">
    <div ref="feedRef" class="message-feed">
      <div v-if="messages.length === 0 && !streamingRun" class="empty-guide">
        <div class="guide-icon">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
            <path d="M12 3l2.6 6.4L21 12l-6.4 2.6L12 21l-2.6-6.4L3 12l6.4-2.6L12 3z" />
          </svg>
        </div>
        <h4>全能多模态 ReAct 创意助手</h4>
        <p v-if="!collabEnabled">
          先用自然语言探讨想法，或上传参考图、在右侧「协作白板」圈画草图，确认方案后再让 AI 出图或沉淀文案版本。
        </p>
        <p v-else>
          当前为多人协作群聊：普通发言实时同步且免费，输入 <strong>@AI</strong> 即可唤醒智能体。
        </p>
        <div class="starter-chips">
          <button
            type="button"
            class="apple-btn apple-btn-xs apple-btn-secondary"
            @click="applyStarter('帮我策划一张赛博朋克风格的城市音乐节海报方案，先讨论构图和配色')"
          >
            讨论海报方案
          </button>
          <button
            type="button"
            class="apple-btn apple-btn-xs apple-btn-secondary"
            @click="applyStarter('帮我生成一张吉卜力水彩风格的日落海边咖啡馆插画')"
          >
            直接生成插画
          </button>
          <button
            type="button"
            class="apple-btn apple-btn-xs apple-btn-secondary"
            @click="applyStarter('围绕「深夜咖啡馆」「城市治愈」写一段适合小红书的种草文案')"
          >
            创作社媒文案
          </button>
        </div>
      </div>

      <div
        v-for="msg in messages"
        :key="msg.id"
        class="msg-row"
        :class="msg.senderType === 'ASSISTANT' ? 'is-ai' : msg.senderUserId === currentUserId ? 'is-self' : 'is-peer'"
      >
        <div class="msg-meta">
          <strong>{{ msg.senderNickname || (msg.senderType === 'ASSISTANT' ? 'AI 创意助手' : '成员') }}</strong>
          <span v-if="msg.senderType === 'USER' && collabEnabled && msg.mentionAi" class="apple-pill apple-pill-blue">
            @AI
          </span>
          <span class="msg-time tabular">{{ formatTime(msg.createdAt) }}</span>
        </div>

        <el-collapse v-if="msg.senderType === 'ASSISTANT' && msg.toolSteps.length > 0" class="tool-steps-collapse">
          <el-collapse-item :title="summarizeSteps(msg.toolSteps)" name="steps">
            <div v-for="step in msg.toolSteps" :key="step.stepIndex" class="tool-step-row">
              <span class="apple-pill" :class="step.status === 'FAILED' ? 'apple-pill-red' : 'apple-pill-green'">
                {{ step.status === 'FAILED' ? '失败' : '完成' }}
              </span>
              <span class="step-name">{{ toolDisplayName(step.toolName) }}</span>
              <span class="step-summary">{{ step.summary }}</span>
              <span v-if="step.durationMs > 0" class="step-ms tabular">{{ step.durationMs }}ms</span>
            </div>
          </el-collapse-item>
        </el-collapse>

        <div class="msg-bubble">
          <div v-if="msg.attachments.length > 0" class="msg-attachments">
            <div v-for="att in msg.attachments" :key="att.attachmentKey" class="att-thumb">
              <img :src="att.fileUrl" :alt="att.attachmentKey" />
              <span>{{ att.sourceType === 'WHITEBOARD_SNAPSHOT' ? '白板快照' : att.attachmentKey }}</span>
            </div>
          </div>
          <div class="msg-text">{{ msg.content }}</div>
          <div v-if="msg.senderType === 'ASSISTANT' && msg.totalTokens > 0" class="msg-usage tabular">
            Token {{ msg.totalTokens }}（输入 {{ msg.promptTokens }} / 输出 {{ msg.completionTokens }}）· 消耗
            {{ msg.creditsCharged }} 点
          </div>
        </div>
      </div>

      <!-- Streaming AI message -->
      <div v-if="streamingRun" class="msg-row is-ai">
        <div class="msg-meta">
          <strong>AI 创意助手</strong>
          <span class="apple-pill apple-pill-amber">
            <span class="status-dot dot-amber" />
            响应中
          </span>
        </div>

        <el-collapse v-if="streamingRun.toolSteps.length > 0" model-value="live" class="tool-steps-collapse">
          <el-collapse-item :title="summarizeSteps(streamingRun.toolSteps)" name="live">
            <div v-for="step in streamingRun.toolSteps" :key="step.stepIndex" class="tool-step-row">
              <span
                class="apple-pill"
                :class="
                  step.status === 'RUNNING'
                    ? 'apple-pill-amber'
                    : step.status === 'FAILED'
                      ? 'apple-pill-red'
                      : 'apple-pill-green'
                "
              >
                {{ step.status === 'RUNNING' ? '执行中' : step.status === 'FAILED' ? '失败' : '完成' }}
              </span>
              <span class="step-name">{{ toolDisplayName(step.toolName) }}</span>
              <span class="step-summary">{{ step.summary }}</span>
            </div>
          </el-collapse-item>
        </el-collapse>

        <div class="msg-bubble streaming-bubble">
          <div class="msg-text">{{ streamingRun.content || '正在构思与编排步骤...' }}<span class="cursor">▍</span></div>
        </div>
      </div>
    </div>

    <div v-if="agentRunning || pendingQueueSize > 0" class="queue-bar">
      <span class="apple-pill apple-pill-amber">
        <span class="status-dot dot-amber" />
        AI 处理中
      </span>
      <span class="tabular">待处理队列：{{ pendingQueueSize }} / {{ maxQueueSize }}（群聊讨论不受影响）</span>
    </div>

    <div class="composer">
      <div v-if="pendingAttachments.length > 0" class="pending-att-list">
        <div v-for="att in pendingAttachments" :key="att.attachmentKey" class="pending-att-chip">
          <img :src="att.fileUrl" :alt="att.attachmentKey" />
          <span>{{ att.attachmentKey }}</span>
          <button
            type="button"
            class="remove-att-btn"
            aria-label="移除附件"
            @click="emit('removeAttachment', att.attachmentKey)"
          >
            ×
          </button>
        </div>
      </div>

      <div class="composer-toolbar">
        <input
          ref="fileInputRef"
          type="file"
          accept="image/jpeg,image/png,image/webp"
          style="display: none"
          @change="onFileChosen"
        />
        <button
          type="button"
          class="apple-btn apple-btn-xs apple-btn-secondary"
          :disabled="uploading"
          @click="fileInputRef?.click()"
        >
          {{ uploading ? '上传中...' : '上传参考图' }}
        </button>

        <el-select
          v-model="selectedStyleId"
          size="small"
          clearable
          placeholder="风格标签（可选）"
          style="width: 150px"
        >
          <el-option v-for="s in styles" :key="s.id" :label="s.name" :value="s.id" />
        </el-select>

        <el-checkbox v-model="attachWhiteboardLocal" size="small" :disabled="!whiteboardHasContent">
          附带当前白板{{ whiteboardHasContent ? '（有内容）' : '' }}
        </el-checkbox>

        <button
          v-if="collabEnabled"
          type="button"
          class="apple-btn apple-btn-xs apple-btn-tinted"
          @click="insertAiMention"
        >
          @AI 助手
        </button>
      </div>

      <div v-if="collabEnabled && showMentionMenu" class="mention-popup">
        <div class="mention-option" @click="selectMentionFromPopup">
          <strong>@AI</strong>
          <span>调用全能创意智能体（支持生图与文案）</span>
        </div>
      </div>

      <div class="composer-input-row">
        <el-input
          v-model="draft"
          type="textarea"
          :rows="3"
          maxlength="2000"
          show-word-limit
          :placeholder="
            collabEnabled
              ? '输入群聊消息；输入 @AI 触发智能体（Ctrl/Cmd + Enter 发送）'
              : '与 AI 讨论创意方案、要求生图或撰写文案（Ctrl/Cmd + Enter 发送）'
          "
          @input="onDraftInput"
          @keydown.ctrl.enter.prevent="submitMessage"
          @keydown.meta.enter.prevent="submitMessage"
        />
        <button
          type="button"
          class="apple-btn apple-btn-primary send-btn"
          :disabled="!connected || sending || !draft.trim()"
          @click="submitMessage"
        >
          {{ sending ? '发送中' : '发送' }}
        </button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { nextTick, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { validateImageUpload } from '@/utils/uploadValidation'
import { detectAiMention, type StreamingRunState } from '@/composables/useWorkspaceSocket'
import type {
  SessionAttachmentItem,
  SessionMessageItem,
  StyleTemplate,
  ToolStepItem
} from '@/types/api'

const props = defineProps<{
  messages: SessionMessageItem[]
  streamingRun: StreamingRunState | null
  currentUserId: number
  collabEnabled: boolean
  connected: boolean
  agentRunning: boolean
  pendingQueueSize: number
  maxQueueSize: number
  styles: StyleTemplate[]
  pendingAttachments: SessionAttachmentItem[]
  whiteboardHasContent: boolean
  uploading: boolean
  sending: boolean
  initialDraft?: string
  initialStyleId?: number | null
}>()

const emit = defineEmits<{
  (e: 'uploadFile', file: File): void
  (e: 'removeAttachment', attachmentKey: string): void
  (
    e: 'send',
    payload: {
      content: string
      mentionAi: boolean
      styleTemplateId: number | null
      includeWhiteboard: boolean
    }
  ): void
}>()

const feedRef = ref<HTMLDivElement | null>(null)
const fileInputRef = ref<HTMLInputElement | null>(null)
const draft = ref(props.initialDraft ?? '')
const selectedStyleId = ref<number | null>(props.initialStyleId ?? null)
const attachWhiteboardLocal = ref(false)
const showMentionMenu = ref(false)

watch(
  () => props.initialDraft,
  (val) => {
    if (val) draft.value = val
  }
)

watch(
  () => props.initialStyleId,
  (val) => {
    if (val != null) selectedStyleId.value = val
  }
)

watch(
  () => props.whiteboardHasContent,
  (hasContent, prev) => {
    if (hasContent && !prev) {
      attachWhiteboardLocal.value = true
    } else if (!hasContent) {
      attachWhiteboardLocal.value = false
    }
  },
  { immediate: true }
)

watch(
  () => [props.messages.length, props.streamingRun?.content, props.streamingRun?.toolSteps.length],
  async () => {
    await nextTick()
    if (feedRef.value) {
      feedRef.value.scrollTop = feedRef.value.scrollHeight
    }
  }
)

function onFileChosen(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  const check = validateImageUpload(file)
  if (!check.valid) {
    ElMessage.error(check.reason || '仅支持 JPG/PNG/WEBP 且不超过 10MB 的图片')
    return
  }
  emit('uploadFile', file)
}

function onDraftInput(val: string) {
  showMentionMenu.value = props.collabEnabled && val.endsWith('@')
}

function insertAiMention() {
  if (!detectAiMention(draft.value)) {
    draft.value = draft.value.trim() ? `@AI ${draft.value}` : '@AI '
  }
  showMentionMenu.value = false
}

function selectMentionFromPopup() {
  draft.value = draft.value.replace(/@$/, '@AI ')
  showMentionMenu.value = false
}

function applyStarter(text: string) {
  draft.value = props.collabEnabled ? `@AI ${text}` : text
}

function submitMessage() {
  const content = draft.value.trim()
  if (!content || !props.connected || props.sending) return
  const mentionAi = !props.collabEnabled || detectAiMention(content)
  emit('send', {
    content,
    mentionAi,
    styleTemplateId: selectedStyleId.value,
    includeWhiteboard: attachWhiteboardLocal.value && props.whiteboardHasContent
  })
  draft.value = ''
  showMentionMenu.value = false
}

function toolDisplayName(name: string): string {
  const map: Record<string, string> = {
    list_style_templates: '查询风格模板',
    generate_image: '图像生成',
    publish_copy_version: '文案定稿'
  }
  return map[name] ?? name
}

function summarizeSteps(steps: ToolStepItem[]): string {
  const running = steps.find((s) => s.status === 'RUNNING')
  if (running) {
    return `执行步骤 (${steps.length})：${running.summary}`
  }
  const labels = steps.map((s) => s.summary || toolDisplayName(s.toolName)).join(' · ')
  return `已执行 ${steps.length} 个步骤：${labels}`
}

function formatTime(iso: string): string {
  const d = new Date(iso)
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}
</script>

<style scoped>
.chat-panel {
  display: flex;
  flex-direction: column;
  height: calc(100vh - 250px);
  min-height: 520px;
}

.message-feed {
  flex: 1;
  overflow-y: auto;
  padding: 14px;
  display: flex;
  flex-direction: column;
  gap: 14px;
  background: var(--bg-surface-tertiary);
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-md);
}

.empty-guide {
  margin: auto;
  max-width: 400px;
  text-align: center;
  color: var(--ink-secondary);
}

.guide-icon {
  width: 42px;
  height: 42px;
  border-radius: 12px;
  background: var(--accent-soft);
  color: var(--accent);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 10px;
}

.empty-guide h4 {
  margin: 0 0 6px;
  font-size: 16px;
  font-weight: 600;
  color: var(--ink-primary);
}

.empty-guide p {
  font-size: 13px;
  line-height: 1.6;
  margin: 0;
}

.starter-chips {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 8px;
  margin-top: 14px;
}

.msg-row {
  display: flex;
  flex-direction: column;
  max-width: 88%;
}

.msg-row.is-self {
  align-self: flex-end;
  align-items: flex-end;
}

.msg-row.is-ai,
.msg-row.is-peer {
  align-self: flex-start;
  align-items: flex-start;
}

.msg-meta {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--ink-secondary);
  margin-bottom: 5px;
}

.msg-bubble {
  padding: 11px 15px;
  border-radius: 16px;
  background: var(--bg-surface);
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.04), inset 0 0 0 1px var(--border-hairline);
  color: var(--ink-primary);
  line-height: 1.65;
  font-size: 14px;
}

.msg-row.is-self .msg-bubble {
  background: var(--accent);
  color: #ffffff;
  box-shadow: 0 4px 12px rgba(0, 113, 227, 0.22);
}

.msg-text {
  white-space: pre-wrap;
  word-break: break-word;
}

.msg-attachments {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 8px;
}

.att-thumb {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 3px;
  font-size: 11px;
}

.att-thumb img {
  width: 72px;
  height: 72px;
  object-fit: cover;
  border-radius: 10px;
  border: 1px solid var(--border-hairline);
}

.msg-usage {
  margin-top: 8px;
  padding-top: 6px;
  border-top: 1px dashed var(--border-hairline);
  font-size: 11px;
  color: var(--ink-tertiary);
}

.tool-steps-collapse {
  width: 100%;
  min-width: 280px;
  margin-bottom: 6px;
  border-radius: 12px;
  overflow: hidden;
  border: 1px solid var(--border-hairline);
  background: var(--bg-surface);
}

.tool-steps-collapse :deep(.el-collapse-item__header) {
  height: 36px;
  padding: 0 12px;
  font-size: 12px;
  font-weight: 500;
  color: var(--ink-primary);
  background: var(--bg-surface-secondary);
}

.tool-steps-collapse :deep(.el-collapse-item__content) {
  padding: 8px 12px;
}

.tool-step-row {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  padding: 4px 0;
}

.step-name {
  font-weight: 600;
  color: var(--ink-primary);
}

.step-summary {
  flex: 1;
  color: var(--ink-secondary);
}

.step-ms {
  color: var(--ink-tertiary);
}

.streaming-bubble .cursor {
  display: inline-block;
  margin-left: 2px;
  animation: blink 1s step-end infinite;
}

@keyframes blink {
  50% {
    opacity: 0;
  }
}

.queue-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 12px;
  margin-top: 8px;
  border-radius: 12px;
  background: var(--ios-amber-soft);
  font-size: 12px;
  color: var(--ios-amber);
  font-weight: 500;
}

.composer {
  margin-top: 12px;
  position: relative;
}

.pending-att-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 8px;
}

.pending-att-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 10px 4px 5px;
  border-radius: var(--radius-pill);
  background: var(--bg-surface-secondary);
  font-size: 12px;
  color: var(--ink-primary);
}

.pending-att-chip img {
  width: 26px;
  height: 26px;
  object-fit: cover;
  border-radius: 50%;
}

.remove-att-btn {
  border: none;
  background: transparent;
  color: var(--ink-secondary);
  cursor: pointer;
  font-size: 14px;
  line-height: 1;
  padding: 0 2px;
}

.composer-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;
}

.mention-popup {
  position: absolute;
  bottom: 94px;
  left: 0;
  z-index: 20;
  background: var(--bg-surface);
  border: 1px solid var(--border-hairline);
  border-radius: 14px;
  box-shadow: var(--shadow-card-hover);
  padding: 6px;
}

.mention-option {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 7px 12px;
  border-radius: 9px;
  cursor: pointer;
  font-size: 13px;
}

.mention-option:hover {
  background: var(--accent-soft);
}

.composer-input-row {
  display: flex;
  gap: 10px;
  align-items: stretch;
}

.send-btn {
  height: auto;
  min-width: 82px;
  border-radius: 14px;
}
</style>

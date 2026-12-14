<template>
  <el-drawer
    :model-value="modelValue"
    title="历史创意会话"
    direction="ltr"
    size="330px"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <div class="sidebar-actions">
      <button type="button" class="apple-btn apple-btn-primary new-btn" @click="emit('create')">
        + 新建单人会话
      </button>
    </div>

    <div class="session-list">
      <div
        v-for="item in sessions"
        :key="item.id"
        class="session-item"
        :class="{ active: item.id === activeSessionId }"
        @click="emit('select', item.id)"
      >
        <div class="session-title-row">
          <strong class="session-title">{{ item.title }}</strong>
          <span v-if="item.collabEnabled" class="apple-pill apple-pill-green">协作中</span>
        </div>
        <div class="session-meta tabular">
          <span>{{ presetLabel(item.preset) }} · {{ item.artifactCount }} 个版本</span>
          <span>{{ formatTime(item.lastActivityAt) }}</span>
        </div>
        <div class="session-item-ops" @click.stop>
          <button type="button" class="apple-btn apple-btn-xs apple-btn-ghost" @click="openRename(item)">
            重命名
          </button>
          <button type="button" class="apple-btn apple-btn-xs apple-btn-danger-soft" @click="emit('delete', item.id)">
            删除
          </button>
        </div>
      </div>

      <el-empty v-if="sessions.length === 0" description="暂无历史会话" :image-size="64" />
    </div>

    <el-dialog v-model="renameOpen" title="重命名会话" width="360px" append-to-body>
      <el-input v-model="renameDraft" maxlength="100" show-word-limit placeholder="请输入会话标题" />
      <template #footer>
        <el-button @click="renameOpen = false">取消</el-button>
        <el-button type="primary" @click="confirmRename">确认</el-button>
      </template>
    </el-dialog>
  </el-drawer>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import type { CreativeSessionSummary, SessionPreset } from '@/types/api'

defineProps<{
  modelValue: boolean
  sessions: CreativeSessionSummary[]
  activeSessionId: number | null
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
  (e: 'create'): void
  (e: 'select', sessionId: number): void
  (e: 'rename', payload: { sessionId: number; title: string }): void
  (e: 'delete', sessionId: number): void
}>()

const renameOpen = ref(false)
const renameTargetId = ref<number | null>(null)
const renameDraft = ref('')

function openRename(item: CreativeSessionSummary) {
  renameTargetId.value = item.id
  renameDraft.value = item.title
  renameOpen.value = true
}

function confirmRename() {
  const title = renameDraft.value.trim()
  if (!renameTargetId.value || !title) return
  emit('rename', { sessionId: renameTargetId.value, title })
  renameOpen.value = false
}

function presetLabel(preset: SessionPreset): string {
  const map: Record<SessionPreset, string> = {
    GENERAL: '自由共创',
    IMAGE: '视觉出图',
    COPYWRITING: '文案策划'
  }
  return map[preset] ?? preset
}

function formatTime(iso: string): string {
  const d = new Date(iso)
  return `${d.getMonth() + 1}/${d.getDate()} ${String(d.getHours()).padStart(2, '0')}:${String(
    d.getMinutes()
  ).padStart(2, '0')}`
}
</script>

<style scoped>
.sidebar-actions {
  margin-bottom: 14px;
}

.new-btn {
  width: 100%;
}

.session-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.session-item {
  border-radius: 14px;
  padding: 12px 14px;
  background: var(--bg-surface-tertiary);
  border: 1px solid var(--border-hairline);
  cursor: pointer;
  transition: all 0.18s var(--ease-apple);
}

.session-item:hover {
  border-color: var(--border-subtle);
  background: var(--bg-surface);
}

.session-item.active {
  border-color: var(--accent);
  background: var(--accent-soft);
}

.session-title-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.session-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ink-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.session-meta {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  color: var(--ink-secondary);
  margin-top: 6px;
}

.session-item-ops {
  display: flex;
  justify-content: flex-end;
  gap: 6px;
  margin-top: 8px;
}
</style>

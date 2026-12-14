<template>
  <div class="artifact-panel">
    <div class="artifact-toolbar">
      <div class="apple-segmented">
        <button type="button" :class="{ active: typeFilter === 'ALL' }" @click="typeFilter = 'ALL'">
          全部 ({{ artifacts.length }})
        </button>
        <button type="button" :class="{ active: typeFilter === 'IMAGE' }" @click="typeFilter = 'IMAGE'">
          图片 ({{ imageCount }})
        </button>
        <button type="button" :class="{ active: typeFilter === 'TEXT' }" @click="typeFilter = 'TEXT'">
          文案 ({{ textCount }})
        </button>
      </div>

      <div v-if="activeArtifact" class="version-actions">
        <button
          v-if="activeArtifact.artifactType === 'IMAGE'"
          type="button"
          class="apple-btn apple-btn-xs apple-btn-secondary"
          @click="emit('loadToWhiteboard', activeArtifact)"
        >
          载入白板修改
        </button>
        <button
          v-if="activeArtifact.artifactType === 'IMAGE'"
          type="button"
          class="apple-btn apple-btn-xs apple-btn-secondary"
          @click="emit('setAsReference', activeArtifact)"
        >
          设为参考图
        </button>
        <button
          v-if="activeArtifact.artifactType === 'IMAGE'"
          type="button"
          class="apple-btn apple-btn-xs apple-btn-tinted"
          @click="exportOpen = true"
        >
          一键导出
        </button>
        <button
          v-if="activeArtifact.artifactType === 'TEXT'"
          type="button"
          class="apple-btn apple-btn-xs apple-btn-secondary"
          @click="copyActiveText"
        >
          复制全文
        </button>
        <button type="button" class="apple-btn apple-btn-xs apple-btn-primary" @click="openSaveModal">
          保存到我的作品
        </button>
      </div>
    </div>

    <div v-if="filteredArtifacts.length > 0" class="version-strip">
      <button
        v-for="art in filteredArtifacts"
        :key="art.id"
        type="button"
        class="version-pill tabular"
        :class="{ active: activeArtifact?.id === art.id }"
        @click="selectedId = art.id"
      >
        v{{ art.versionNo }} · {{ art.artifactType === 'IMAGE' ? '图' : '文' }} · {{ truncate(art.title, 10) }}
      </button>
    </div>

    <div v-if="activeArtifact" class="artifact-viewer">
      <div class="artifact-header-meta">
        <div class="title-cluster">
          <strong class="artifact-title tabular">v{{ activeArtifact.versionNo }} · {{ activeArtifact.title }}</strong>
          <span v-if="activeArtifact.styleName" class="apple-pill apple-pill-blue">
            {{ activeArtifact.styleName }}
          </span>
          <span v-if="activeArtifact.textCategory" class="apple-pill apple-pill-neutral">
            {{ activeArtifact.textCategory === 'STORY' ? '创意故事' : '社媒文案' }}
          </span>
        </div>
        <span class="creator-meta tabular">
          {{ activeArtifact.createdByNickname }} · {{ formatTime(activeArtifact.createdAt) }}
        </span>
      </div>

      <div v-if="activeArtifact.artifactType === 'IMAGE'" class="image-preview-wrap">
        <div v-if="activeArtifact.sourceImageUrl" class="compare-toggle">
          <div class="apple-segmented">
            <button type="button" :class="{ active: !showCompare }" @click="showCompare = false">仅看成品</button>
            <button type="button" :class="{ active: showCompare }" @click="showCompare = true">对比原图 / 白板</button>
          </div>
        </div>
        <div :class="showCompare && activeArtifact.sourceImageUrl ? 'compare-grid' : 'single-image'">
          <div v-if="showCompare && activeArtifact.sourceImageUrl" class="img-box">
            <span class="img-label">参考原图 / 白板快照</span>
            <img :src="activeArtifact.sourceImageUrl" alt="参考图" />
          </div>
          <div class="img-box">
            <span class="img-label tabular">成品 v{{ activeArtifact.versionNo }}</span>
            <img :src="activeArtifact.imageUrl || ''" :alt="activeArtifact.title" />
          </div>
        </div>
      </div>

      <div v-else class="text-preview-wrap">
        <div v-if="activeArtifact.keywords" class="keywords-row">
          <span>关键词</span>
          <span v-for="kw in activeArtifact.keywords.split(',')" :key="kw" class="apple-pill apple-pill-neutral">
            {{ kw }}
          </span>
        </div>
        <el-input
          v-model="editableText"
          type="textarea"
          :rows="12"
          maxlength="5000"
          show-word-limit
        />
        <div class="text-edit-footer">
          <button
            type="button"
            class="apple-btn apple-btn-sm apple-btn-tinted"
            :disabled="savingTextEdit || editableText.trim() === (activeArtifact.textContent ?? '').trim()"
            @click="handleSaveTextEdit"
          >
            {{ savingTextEdit ? '保存中...' : '保存微调到当前版本' }}
          </button>
        </div>
      </div>
    </div>

    <el-empty v-else description="在左侧与 AI 讨论并要求生成图片或文案，成品将按 v1 / v2... 版本展示在此" />

    <ExportModal
      v-model="exportOpen"
      :session-id="sessionId"
      :artifact-id="activeArtifact?.id ?? null"
      :work-title="activeArtifact?.title"
    />

    <el-dialog v-model="saveWorkOpen" title="保存到我的作品" width="420px">
      <el-form label-position="top">
        <el-form-item label="作品标题（保存后归属当前账号，默认私有）">
          <el-input v-model="saveWorkTitle" maxlength="100" show-word-limit placeholder="请输入作品标题" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="saveWorkOpen = false">取消</el-button>
        <el-button type="primary" :loading="savingWork" @click="confirmSaveToWork">确认保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { saveArtifactToWork, updateTextArtifact } from '@/api/workspace'
import { extractErrorMessage } from '@/api/client'
import ExportModal from '@/components/ExportModal.vue'
import type { SessionArtifactItem } from '@/types/api'

const props = defineProps<{
  sessionId: number
  artifacts: SessionArtifactItem[]
}>()

const emit = defineEmits<{
  (e: 'loadToWhiteboard', artifact: SessionArtifactItem): void
  (e: 'setAsReference', artifact: SessionArtifactItem): void
  (e: 'artifactUpdated', artifact: SessionArtifactItem): void
}>()

const router = useRouter()
const typeFilter = ref<'ALL' | 'IMAGE' | 'TEXT'>('ALL')
const selectedId = ref<number | null>(null)
const showCompare = ref(false)
const editableText = ref('')
const savingTextEdit = ref(false)
const exportOpen = ref(false)
const saveWorkOpen = ref(false)
const saveWorkTitle = ref('')
const savingWork = ref(false)

const imageCount = computed(() => props.artifacts.filter((a) => a.artifactType === 'IMAGE').length)
const textCount = computed(() => props.artifacts.filter((a) => a.artifactType === 'TEXT').length)

const filteredArtifacts = computed(() => {
  if (typeFilter.value === 'ALL') return props.artifacts
  return props.artifacts.filter((a) => a.artifactType === typeFilter.value)
})

const activeArtifact = computed<SessionArtifactItem | null>(() => {
  if (filteredArtifacts.value.length === 0) return null
  const found = filteredArtifacts.value.find((a) => a.id === selectedId.value)
  return found ?? filteredArtifacts.value[0]
})

watch(
  () => props.artifacts.length,
  (nextLen, prevLen) => {
    if (nextLen > (prevLen ?? 0) && props.artifacts.length > 0) {
      selectedId.value = props.artifacts[0].id
    }
  },
  { immediate: true }
)

watch(
  activeArtifact,
  (art) => {
    editableText.value = art?.textContent ?? ''
    showCompare.value = false
  },
  { immediate: true }
)

async function handleSaveTextEdit() {
  if (!activeArtifact.value || activeArtifact.value.artifactType !== 'TEXT') return
  const text = editableText.value.trim()
  if (!text) {
    ElMessage.warning('文案正文不能为空')
    return
  }
  savingTextEdit.value = true
  try {
    const updated = await updateTextArtifact(props.sessionId, activeArtifact.value.id, {
      textContent: text
    })
    emit('artifactUpdated', updated)
    ElMessage.success('已保存文案微调')
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '保存文案微调失败'))
  } finally {
    savingTextEdit.value = false
  }
}

async function copyActiveText() {
  const text = editableText.value.trim()
  if (!text) return
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success('已复制到剪贴板')
  } catch {
    ElMessage.warning('浏览器不支持剪贴板写入，请手动复制')
  }
}

function openSaveModal() {
  if (!activeArtifact.value) return
  saveWorkTitle.value = activeArtifact.value.title
  saveWorkOpen.value = true
}

async function confirmSaveToWork() {
  if (!activeArtifact.value) return
  const title = saveWorkTitle.value.trim()
  if (!title) {
    ElMessage.warning('请输入作品标题')
    return
  }
  savingWork.value = true
  try {
    await saveArtifactToWork(props.sessionId, activeArtifact.value.id, {
      title,
      textContent: activeArtifact.value.artifactType === 'TEXT' ? editableText.value.trim() : undefined
    })
    saveWorkOpen.value = false
    ElMessageBox.confirm('作品已保存至「我的作品」，是否立即前往查看或投稿至灵感画廊？', '保存成功', {
      confirmButtonText: '前往我的作品',
      cancelButtonText: '继续创作',
      type: 'success'
    })
      .then(() => router.push('/works'))
      .catch(() => {})
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '保存至我的作品失败'))
  } finally {
    savingWork.value = false
  }
}

function truncate(str: string, max: number): string {
  return str.length <= max ? str : `${str.slice(0, max)}…`
}

function formatTime(iso: string): string {
  const d = new Date(iso)
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}
</script>

<style scoped>
.artifact-panel {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.artifact-toolbar {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
}

.version-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
}

.version-strip {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
  padding: 10px 12px;
  background: var(--bg-surface-tertiary);
  border: 1px solid var(--border-hairline);
  border-radius: 14px;
}

.version-pill {
  border: none;
  padding: 5px 12px;
  border-radius: var(--radius-pill);
  font-size: 12px;
  font-weight: 500;
  color: var(--ink-secondary);
  background: var(--bg-surface);
  box-shadow: inset 0 0 0 1px var(--border-hairline);
  cursor: pointer;
  transition: all 0.16s var(--ease-apple);
}

.version-pill:hover {
  color: var(--ink-primary);
}

.version-pill.active {
  background: var(--ink-primary);
  color: #ffffff;
  box-shadow: none;
}

.artifact-viewer {
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-md);
  padding: 16px;
  background: var(--bg-surface-tertiary);
}

.artifact-header-meta {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  margin-bottom: 14px;
}

.title-cluster {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.artifact-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--ink-primary);
}

.creator-meta {
  font-size: 12px;
  color: var(--ink-tertiary);
}

.compare-toggle {
  margin-bottom: 12px;
}

.compare-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.single-image .img-box,
.compare-grid .img-box {
  background: var(--bg-surface);
  border: 1px solid var(--border-hairline);
  border-radius: 14px;
  padding: 12px;
  text-align: center;
}

.img-label {
  display: block;
  font-size: 12px;
  color: var(--ink-secondary);
  margin-bottom: 8px;
  font-weight: 600;
}

.img-box img {
  max-width: 100%;
  max-height: 410px;
  object-fit: contain;
  border-radius: 10px;
}

.keywords-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin-bottom: 10px;
  font-size: 12px;
  color: var(--ink-secondary);
}

.text-edit-footer {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
</style>

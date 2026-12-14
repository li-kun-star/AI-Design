<template>
  <div class="studio-page">
    <div class="apple-page-header">
      <div>
        <h1 class="apple-page-title">风格迁移工坊</h1>
        <p class="apple-page-desc">上传图像并应用艺术风格模板，获取 AI 配色与构图建议，一键导出多场景尺寸。</p>
      </div>
      <div class="header-pills">
        <span class="apple-pill apple-pill-neutral">风格迁移 · 2 点数/次</span>
        <span class="apple-pill apple-pill-neutral">设计建议 · 1 点数/次</span>
      </div>
    </div>

    <div class="studio-grid">
      <!-- Left Control Column -->
      <div class="apple-card control-card">
        <div class="field">
          <div class="field-label">
            <span>1. 原始图像</span>
            <span class="field-hint">JPG / PNG / WEBP ≤ 10 MB</span>
          </div>
          <div
            class="dropzone"
            :class="{ 'is-dragover': isDragover, 'has-image': !!previewUrl }"
            @click="triggerFilePicker"
            @dragover.prevent="isDragover = true"
            @dragleave.prevent="isDragover = false"
            @drop.prevent="onFileDrop"
          >
            <input
              ref="fileInputRef"
              type="file"
              accept="image/jpeg,image/png,image/webp"
              class="hidden-input"
              @change="onFileSelected"
            />
            <template v-if="previewUrl">
              <div class="dropzone-preview">
                <img :src="previewUrl" alt="原图预览" />
              </div>
              <div class="dropzone-overlay">
                <span class="file-name">{{ selectedFile?.name || '已选择图像' }}</span>
                <span class="change-link">更换图片</span>
              </div>
            </template>
            <template v-else>
              <div class="dropzone-empty">
                <div class="upload-icon-wrap">
                  <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
                    <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" />
                    <polyline points="17 8 12 3 7 8" />
                    <line x1="12" y1="3" x2="12" y2="15" />
                  </svg>
                </div>
                <div class="upload-title">点击上传或拖拽图片到此处</div>
                <div class="upload-sub">支持 JPG、PNG、WEBP，最大 10 MB</div>
              </div>
            </template>
          </div>
        </div>

        <div class="field">
          <div class="field-label">
            <span>2. 艺术风格模板</span>
            <span class="field-hint">{{ selectedStyle?.name || '请选择风格' }}</span>
          </div>
          <div class="style-grid">
            <button
              v-for="style in styles"
              :key="style.id"
              type="button"
              class="style-tile"
              :class="{ active: selectedStyleId === style.id }"
              @click="selectedStyleId = style.id"
            >
              <div class="style-thumb">
                <img :src="style.coverImageUrl" :alt="style.name" />
              </div>
              <div class="style-tile-name">
                <span>{{ style.name }}</span>
                <span class="style-check">✓</span>
              </div>
            </button>
          </div>
        </div>

        <div class="field">
          <div class="field-label">
            <span>3. 作品标题</span>
            <span class="field-hint">可选</span>
          </div>
          <el-input v-model="workTitle" maxlength="100" placeholder="例如：雨夜霓虹街角" />
        </div>

        <div class="action-stack">
          <el-button
            type="primary"
            size="large"
            :loading="transferring"
            :disabled="!selectedFile || !selectedStyleId"
            class="full-action-btn"
            @click="handleStyleTransfer"
          >
            生成风格化作品 · 消耗 2 点数
          </el-button>
          <el-button
            size="large"
            :loading="advising"
            :disabled="!selectedFile && !resultWork"
            class="full-action-btn"
            @click="handleDesignAdvice"
          >
            智能配色与构图建议 · 消耗 1 点数
          </el-button>
        </div>
      </div>

      <!-- Right Preview & Assistant Column -->
      <div class="apple-card preview-card">
        <div class="apple-card-header preview-header">
          <div>
            <h2 class="apple-card-title">生成预览与智能设计助手</h2>
            <p class="apple-card-subtitle">
              {{
                resultWork
                  ? `当前风格：${resultWork.styleName || selectedStyle?.name || ''} · 支持滑块拖动与并排对比`
                  : '上传图片并选择艺术风格后，实时呈现前后对比效果'
              }}
            </p>
          </div>
          <div v-if="resultWork" class="preview-tools">
            <div class="apple-segmented">
              <button
                type="button"
                :class="{ active: compareMode === 'slider' }"
                @click="compareMode = 'slider'"
              >
                滑块对比
              </button>
              <button
                type="button"
                :class="{ active: compareMode === 'split' }"
                @click="compareMode = 'split'"
              >
                并排视图
              </button>
            </div>
            <button type="button" class="apple-btn apple-btn-sm apple-btn-tinted" @click="exportOpen = true">
              导出尺寸
            </button>
          </div>
        </div>

        <div class="stage-wrap">
          <template v-if="resultWork">
            <!-- Interactive Split Slider Compare -->
            <div
              v-if="compareMode === 'slider'"
              ref="sliderWrapRef"
              class="slider-compare"
              @pointerdown="startSliderDrag"
            >
              <div class="layer layer-after">
                <img :src="resultWork.imageUrl || ''" alt="风格迁移结果" draggable="false" />
              </div>
              <div class="layer layer-before" :style="{ clipPath: `inset(0 ${100 - sliderPercent}% 0 0)` }">
                <img :src="resultWork.sourceImageUrl || previewUrl" alt="原图" draggable="false" />
              </div>
              <div class="slider-divider" :style="{ left: `${sliderPercent}%` }">
                <div class="slider-knob">⇄</div>
              </div>
              <span class="slider-badge left">原图</span>
              <span class="slider-badge right">{{ resultWork.styleName || '风格结果' }}</span>
            </div>

            <!-- Side-by-side Compare -->
            <div v-else class="compare-grid">
              <div class="compare-pane">
                <div class="pane-top">
                  <span>原始图像</span>
                  <span class="apple-pill apple-pill-neutral">原图</span>
                </div>
                <div class="pane-media">
                  <img :src="resultWork.sourceImageUrl || previewUrl" alt="原图" />
                </div>
              </div>
              <div class="compare-pane">
                <div class="pane-top">
                  <span>风格迁移结果</span>
                  <span class="apple-pill apple-pill-blue">{{ resultWork.styleName }}</span>
                </div>
                <div class="pane-media">
                  <img :src="resultWork.imageUrl || ''" alt="生成结果" />
                </div>
              </div>
            </div>
          </template>

          <div v-else class="empty-stage">
            <div class="empty-icon">
              <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6">
                <rect x="3" y="3" width="18" height="18" rx="4" />
                <circle cx="8.5" cy="8.5" r="1.5" />
                <polyline points="21 15 16 10 5 21" />
              </svg>
            </div>
            <div class="empty-title">准备开始创作</div>
            <p class="empty-desc">在左侧上传原始图片并选择艺术风格模板，即可生成风格化作品</p>
          </div>

          <!-- Shimmer Loading Overlay -->
          <div v-if="transferring" class="shimmer-overlay">
            <div class="apple-spinner" />
            <div class="shimmer-title">正在渲染风格迁移…</div>
            <div class="shimmer-sub">保留原始构图，注入艺术笔触与光影</div>
          </div>
        </div>

        <!-- AI Design Advice Panel -->
        <div v-if="advice" class="advice-panel">
          <div class="advice-header">
            <h3>AI 智能配色与构图建议</h3>
            <span class="apple-pill apple-pill-green">
              <span class="status-dot dot-green" /> 点击色卡复制色值
            </span>
          </div>

          <div class="swatch-list">
            <button
              v-for="c in advice.colors"
              :key="c.hex + c.role"
              type="button"
              class="swatch-card"
              @click="copyHex(c.hex)"
            >
              <div class="swatch-color" :style="{ backgroundColor: c.hex }" />
              <div class="swatch-meta">
                <div class="swatch-top">
                  <strong class="swatch-hex">{{ c.hex }}</strong>
                  <span class="apple-pill apple-pill-neutral role-tag">{{ roleLabel(c.role) }}</span>
                </div>
                <p>{{ c.usage }}</p>
              </div>
            </button>
          </div>

          <div v-if="advice.compositionTips.length > 0" class="tips-group">
            <div v-for="(tip, idx) in advice.compositionTips" :key="idx" class="tip-row">
              <span class="tip-num tabular">{{ idx + 1 }}</span>
              <span>{{ tip }}</span>
            </div>
          </div>
        </div>
      </div>
    </div>

    <ExportModal
      v-model="exportOpen"
      :work-id="resultWork?.id ?? null"
      :work-title="resultWork?.title"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchEnabledStyles, requestDesignAdvice, runStyleTransfer } from '@/api/studio'
import { extractErrorMessage } from '@/api/client'
import { useCreatorAuthStore } from '@/stores/creatorAuth'
import { validateImageUpload } from '@/utils/uploadValidation'
import ExportModal from '@/components/ExportModal.vue'
import type { ColorSuggestion, DesignAdviceResponse, StyleTemplate, WorkItem } from '@/types/api'

const auth = useCreatorAuthStore()

const styles = ref<StyleTemplate[]>([])
const selectedStyleId = ref<number | null>(null)
const selectedFile = ref<File | null>(null)
const previewUrl = ref<string>('')
const workTitle = ref('')
const transferring = ref(false)
const advising = ref(false)
const resultWork = ref<WorkItem | null>(null)
const advice = ref<DesignAdviceResponse | null>(null)
const exportOpen = ref(false)
const fileInputRef = ref<HTMLInputElement | null>(null)
const isDragover = ref(false)

const compareMode = ref<'slider' | 'split'>('slider')
const sliderPercent = ref(50)
const sliderWrapRef = ref<HTMLDivElement | null>(null)
let draggingSlider = false

const selectedStyle = computed(() => styles.value.find((s) => s.id === selectedStyleId.value) ?? null)

onMounted(async () => {
  window.addEventListener('pointermove', onSliderMove)
  window.addEventListener('pointerup', onSliderUp)
  try {
    styles.value = await fetchEnabledStyles()
    if (styles.value.length > 0) {
      selectedStyleId.value = styles.value[0].id
    }
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '加载风格模板失败'))
  }
})

onBeforeUnmount(() => {
  window.removeEventListener('pointermove', onSliderMove)
  window.removeEventListener('pointerup', onSliderUp)
})

function triggerFilePicker() {
  fileInputRef.value?.click()
}

function applyFile(file: File) {
  const check = validateImageUpload(file)
  if (!check.valid) {
    ElMessage.error(check.reason || '图片格式或大小不符合要求')
    if (fileInputRef.value) fileInputRef.value.value = ''
    selectedFile.value = null
    previewUrl.value = ''
    return
  }
  selectedFile.value = file
  previewUrl.value = URL.createObjectURL(file)
}

function onFileSelected(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  applyFile(file)
}

function onFileDrop(event: DragEvent) {
  isDragover.value = false
  const file = event.dataTransfer?.files?.[0]
  if (file) {
    applyFile(file)
  }
}

function updateSliderPos(clientX: number) {
  const el = sliderWrapRef.value
  if (!el) return
  const rect = el.getBoundingClientRect()
  const pct = ((clientX - rect.left) / rect.width) * 100
  sliderPercent.value = Math.max(4, Math.min(96, pct))
}

function startSliderDrag(event: PointerEvent) {
  draggingSlider = true
  updateSliderPos(event.clientX)
}

function onSliderMove(event: PointerEvent) {
  if (!draggingSlider) return
  updateSliderPos(event.clientX)
}

function onSliderUp() {
  draggingSlider = false
}

async function handleStyleTransfer() {
  if (!selectedFile.value || !selectedStyleId.value) return
  transferring.value = true
  try {
    const res = await runStyleTransfer(selectedFile.value, selectedStyleId.value, workTitle.value)
    resultWork.value = res.work
    sliderPercent.value = 50
    auth.updateCredits(res.remainingCredits)
    ElMessage.success('风格迁移成功，已自动保存至我的作品')
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '风格迁移失败'))
  } finally {
    transferring.value = false
  }
}

async function handleDesignAdvice() {
  advising.value = true
  try {
    const res = await requestDesignAdvice(
      resultWork.value
        ? { workId: resultWork.value.id }
        : { image: selectedFile.value ?? undefined }
    )
    advice.value = res
    auth.updateCredits(res.remainingCredits)
    ElMessage.success('已生成配色与构图建议')
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '获取智能设计建议失败'))
  } finally {
    advising.value = false
  }
}

async function copyHex(hex: string) {
  try {
    await navigator.clipboard.writeText(hex)
    ElMessage.success(`已复制色值 ${hex}`)
  } catch {
    ElMessage.info(`色值：${hex}`)
  }
}

function roleLabel(role: ColorSuggestion['role']): string {
  const labels: Record<ColorSuggestion['role'], string> = {
    PRIMARY: '主色',
    SECONDARY: '辅色',
    ACCENT: '强调色'
  }
  return labels[role] || role
}
</script>

<style scoped>
.header-pills {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.studio-grid {
  display: grid;
  grid-template-columns: 420px 1fr;
  gap: 22px;
  align-items: start;
}

.field {
  margin-bottom: 20px;
}

.field-label {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-primary);
  margin-bottom: 8px;
}

.field-hint {
  font-size: 12px;
  font-weight: 400;
  color: var(--ink-tertiary);
}

.hidden-input {
  display: none;
}

.dropzone {
  border: 1.5px dashed rgba(0, 0, 0, 0.14);
  border-radius: var(--radius-md);
  background: var(--bg-surface-tertiary);
  padding: 14px;
  cursor: pointer;
  transition: all 0.2s var(--ease-apple);
  position: relative;
}

.dropzone:hover,
.dropzone.is-dragover {
  border-color: var(--accent);
  background: rgba(0, 113, 227, 0.03);
}

.dropzone-empty {
  padding: 28px 12px;
  text-align: center;
}

.upload-icon-wrap {
  width: 44px;
  height: 44px;
  border-radius: 13px;
  background: var(--bg-surface);
  color: var(--ink-primary);
  box-shadow: var(--shadow-card);
  display: flex;
  align-items: center;
  justify-content: center;
  margin: 0 auto 12px;
}

.upload-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ink-primary);
}

.upload-sub {
  font-size: 12px;
  color: var(--ink-tertiary);
  margin-top: 4px;
}

.dropzone-preview {
  width: 100%;
  height: 180px;
  border-radius: 12px;
  overflow: hidden;
  background: var(--bg-surface-secondary);
  display: flex;
  align-items: center;
  justify-content: center;
}

.dropzone-preview img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.dropzone-overlay {
  position: absolute;
  inset: auto 22px 22px 22px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  background: rgba(255, 255, 255, 0.86);
  backdrop-filter: blur(12px);
  padding: 6px 12px;
  border-radius: 10px;
  font-size: 12px;
  box-shadow: 0 2px 10px rgba(0, 0, 0, 0.08);
}

.file-name {
  font-weight: 500;
  color: var(--ink-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.change-link {
  color: var(--accent);
  font-weight: 600;
  flex-shrink: 0;
}

.style-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
}

.style-tile {
  border: none;
  border-radius: 14px;
  padding: 6px;
  background: var(--bg-surface-tertiary);
  box-shadow: inset 0 0 0 1px var(--border-hairline);
  cursor: pointer;
  transition: all 0.2s var(--ease-apple);
  text-align: left;
}

.style-tile:hover {
  background: var(--bg-surface);
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.06), inset 0 0 0 1px rgba(0, 0, 0, 0.1);
}

.style-tile.active {
  background: var(--bg-surface);
  box-shadow: 0 4px 14px rgba(0, 113, 227, 0.14), inset 0 0 0 2px var(--accent);
}

.style-thumb {
  width: 100%;
  height: 62px;
  border-radius: 9px;
  overflow: hidden;
  margin-bottom: 6px;
  background: var(--bg-surface-secondary);
}

.style-thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.style-tile-name {
  font-size: 12px;
  font-weight: 600;
  color: var(--ink-primary);
  padding: 0 3px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 4px;
}

.style-check {
  width: 15px;
  height: 15px;
  border-radius: 50%;
  background: var(--accent);
  color: #ffffff;
  font-size: 10px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  opacity: 0;
  transform: scale(0.6);
  transition: all 0.2s var(--ease-spring);
}

.style-tile.active .style-check {
  opacity: 1;
  transform: scale(1);
}

.action-stack {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-top: 22px;
}

.full-action-btn {
  width: 100%;
  margin-left: 0 !important;
  height: 44px;
}

.preview-header {
  flex-wrap: wrap;
}

.preview-tools {
  display: flex;
  align-items: center;
  gap: 10px;
}

.stage-wrap {
  position: relative;
}

.slider-compare {
  position: relative;
  width: 100%;
  aspect-ratio: 16 / 10;
  border-radius: var(--radius-md);
  overflow: hidden;
  user-select: none;
  background: var(--bg-surface-secondary);
  cursor: ew-resize;
  border: 1px solid var(--border-hairline);
}

.slider-compare .layer {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #efeff4;
}

.slider-compare .layer img {
  width: 100%;
  height: 100%;
  object-fit: contain;
  display: block;
}

.slider-divider {
  position: absolute;
  top: 0;
  bottom: 0;
  width: 2px;
  background: rgba(255, 255, 255, 0.94);
  box-shadow: 0 0 10px rgba(0, 0, 0, 0.25);
  pointer-events: none;
}

.slider-knob {
  position: absolute;
  top: 50%;
  left: 50%;
  transform: translate(-50%, -50%);
  width: 34px;
  height: 34px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.95);
  box-shadow: 0 3px 12px rgba(0, 0, 0, 0.22);
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ink-primary);
  font-size: 13px;
  font-weight: 700;
}

.slider-badge {
  position: absolute;
  top: 12px;
  padding: 4px 10px;
  border-radius: var(--radius-pill);
  background: rgba(29, 29, 31, 0.68);
  backdrop-filter: blur(10px);
  color: #ffffff;
  font-size: 11px;
  font-weight: 500;
  pointer-events: none;
}

.slider-badge.left { left: 12px; }
.slider-badge.right { right: 12px; }

.compare-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
}

.compare-pane {
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-md);
  overflow: hidden;
  background: var(--bg-surface-tertiary);
}

.pane-top {
  padding: 10px 14px;
  font-size: 12px;
  font-weight: 600;
  color: var(--ink-secondary);
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid var(--border-hairline);
  background: var(--bg-surface);
}

.pane-media {
  aspect-ratio: 4 / 3;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #efeff4;
}

.pane-media img {
  width: 100%;
  height: 100%;
  object-fit: contain;
  display: block;
}

.empty-stage {
  border-radius: var(--radius-md);
  border: 1px solid var(--border-hairline);
  background: var(--bg-surface-tertiary);
  padding: 72px 24px;
  text-align: center;
}

.empty-icon {
  width: 56px;
  height: 56px;
  border-radius: 16px;
  background: var(--bg-surface);
  color: var(--ink-secondary);
  box-shadow: var(--shadow-card);
  display: flex;
  align-items: center;
  justify-content: center;
  margin: 0 auto 14px;
}

.empty-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--ink-primary);
}

.empty-desc {
  font-size: 13.5px;
  color: var(--ink-secondary);
  margin: 6px 0 0;
}

.shimmer-overlay {
  position: absolute;
  inset: 0;
  border-radius: var(--radius-md);
  background: rgba(255, 255, 255, 0.78);
  backdrop-filter: blur(12px);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  z-index: 10;
}

.apple-spinner {
  width: 26px;
  height: 26px;
  border: 2.5px solid rgba(0, 113, 227, 0.18);
  border-top-color: var(--accent);
  border-radius: 50%;
  animation: spin 0.75s linear infinite;
}

.shimmer-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ink-primary);
}

.shimmer-sub {
  font-size: 12px;
  color: var(--ink-secondary);
}

@keyframes spin {
  to { transform: rotate(360deg); }
}

.advice-panel {
  margin-top: 24px;
  padding-top: 20px;
  border-top: 1px solid var(--border-hairline);
}

.advice-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 12px;
}

.advice-header h3 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
}

.swatch-list {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(185px, 1fr));
  gap: 10px;
}

.swatch-card {
  display: flex;
  gap: 11px;
  border: 1px solid var(--border-hairline);
  border-radius: 13px;
  padding: 10px 12px;
  align-items: center;
  background: var(--bg-surface-tertiary);
  cursor: pointer;
  text-align: left;
  transition: all 0.18s var(--ease-apple);
}

.swatch-card:hover {
  background: var(--bg-surface);
  box-shadow: 0 3px 10px rgba(0, 0, 0, 0.05);
}

.swatch-color {
  width: 34px;
  height: 34px;
  border-radius: 10px;
  flex-shrink: 0;
  box-shadow: inset 0 0 0 1px rgba(0, 0, 0, 0.08);
}

.swatch-meta {
  min-width: 0;
  flex: 1;
}

.swatch-top {
  display: flex;
  align-items: center;
  gap: 6px;
}

.swatch-hex {
  font-family: var(--font-mono);
  font-size: 12.5px;
  color: var(--ink-primary);
}

.role-tag {
  padding: 2px 7px;
  font-size: 11px;
}

.swatch-meta p {
  margin: 4px 0 0;
  font-size: 11.5px;
  color: var(--ink-secondary);
  line-height: 1.4;
}

.tips-group {
  margin-top: 16px;
  background: var(--bg-surface-tertiary);
  border-radius: 14px;
  border: 1px solid var(--border-hairline);
  overflow: hidden;
}

.tip-row {
  padding: 11px 14px;
  font-size: 13.5px;
  line-height: 1.55;
  color: var(--ink-primary);
  display: flex;
  align-items: flex-start;
  gap: 10px;
  border-bottom: 1px solid var(--border-hairline);
}

.tip-row:last-child {
  border-bottom: none;
}

.tip-num {
  width: 20px;
  height: 20px;
  border-radius: 6px;
  background: var(--accent-soft);
  color: var(--accent);
  font-size: 11px;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  margin-top: 1px;
}

@media (max-width: 1024px) {
  .studio-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .compare-grid {
    grid-template-columns: 1fr;
  }
}
</style>

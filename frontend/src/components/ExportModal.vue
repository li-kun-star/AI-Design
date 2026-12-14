<template>
  <el-dialog v-model="visible" title="一键导出预设尺寸" width="480px" @close="emit('close')">
    <div class="export-body">
      <div class="field">
        <div class="field-label">目标场景尺寸</div>
        <div class="preset-cards">
          <button
            v-for="item in presetOptions"
            :key="item.value"
            type="button"
            class="preset-card"
            :class="{ active: preset === item.value }"
            @click="preset = item.value"
          >
            <div class="ratio-box" :style="item.boxStyle" />
            <div class="preset-text">
              <div class="preset-name">{{ item.title }}</div>
              <div class="preset-sub">{{ item.subtitle }}</div>
            </div>
          </button>
        </div>
      </div>

      <div v-if="preset === 'AVATAR_FRAME_1_1'" class="field">
        <div class="field-label">头像框样式</div>
        <div class="apple-segmented full">
          <button
            v-for="frame in frameOptions"
            :key="frame.value"
            type="button"
            :class="{ active: frameStyle === frame.value }"
            @click="frameStyle = frame.value"
          >
            {{ frame.label }}
          </button>
        </div>
      </div>
    </div>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="exporting" @click="handleExport">立即导出 PNG</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { exportWorkBinary } from '@/api/works'
import { exportArtifactBinary } from '@/api/workspace'
import { extractErrorMessage } from '@/api/client'
import type { ExportPreset, FrameStyle } from '@/types/api'

const props = defineProps<{
  modelValue: boolean
  workId?: number | null
  sessionId?: number | null
  artifactId?: number | null
  workTitle?: string
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
  (e: 'close'): void
}>()

const presetOptions: Array<{
  value: ExportPreset
  title: string
  subtitle: string
  boxStyle: Record<string, string>
}> = [
  {
    value: 'WALLPAPER_9_16',
    title: '手机壁纸',
    subtitle: '9:16 · 高清竖屏',
    boxStyle: { width: '18px', height: '30px' }
  },
  {
    value: 'AVATAR_FRAME_1_1',
    title: '头像框',
    subtitle: '1:1 · 装饰相框',
    boxStyle: { width: '24px', height: '24px', borderRadius: '50%' }
  },
  {
    value: 'SOCIAL_3_4',
    title: '社交配图',
    subtitle: '3:4 · 封面推荐',
    boxStyle: { width: '21px', height: '28px' }
  },
  {
    value: 'SOCIAL_1_1',
    title: '方形配图',
    subtitle: '1:1 · 社交广场',
    boxStyle: { width: '24px', height: '24px' }
  }
]

const frameOptions: Array<{ value: FrameStyle; label: string }> = [
  { value: 'CLASSIC_GOLD', label: '经典鎏金' },
  { value: 'NEON_GLOW', label: '霓虹流光' },
  { value: 'MINIMAL_WHITE', label: '极简纯白' }
]

const visible = ref(props.modelValue)
const preset = ref<ExportPreset>('WALLPAPER_9_16')
const frameStyle = ref<FrameStyle>('CLASSIC_GOLD')
const exporting = ref(false)

watch(
  () => props.modelValue,
  (val) => {
    visible.value = val
  }
)

watch(visible, (val) => {
  emit('update:modelValue', val)
})

async function handleExport() {
  if (!props.workId && !(props.sessionId && props.artifactId)) return
  exporting.value = true
  try {
    const blob = props.workId
      ? await exportWorkBinary(props.workId, preset.value, frameStyle.value)
      : await exportArtifactBinary(props.sessionId!, props.artifactId!, preset.value, frameStyle.value)
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    const baseName = (props.workTitle || `export-${props.workId ?? props.artifactId}`).replace(/\s+/g, '_')
    link.download = `${baseName}_${preset.value.toLowerCase()}.png`
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    URL.revokeObjectURL(url)
    ElMessage.success('导出成功')
    visible.value = false
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '导出失败'))
  } finally {
    exporting.value = false
  }
}
</script>

<style scoped>
.export-body {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.field-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-primary);
  margin-bottom: 10px;
}

.preset-cards {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px;
}

.preset-card {
  padding: 14px;
  border-radius: 14px;
  background: var(--bg-surface-tertiary);
  border: 1.5px solid var(--border-hairline);
  cursor: pointer;
  display: flex;
  align-items: center;
  gap: 12px;
  text-align: left;
  transition: all 0.16s var(--ease-apple);
}

.preset-card:hover {
  background: var(--bg-surface);
  border-color: var(--border-subtle);
}

.preset-card.active {
  background: var(--accent-soft);
  border-color: var(--accent);
}

.ratio-box {
  border: 1.5px solid var(--ink-secondary);
  border-radius: 4px;
  background: var(--bg-surface);
  flex-shrink: 0;
}

.preset-card.active .ratio-box {
  border-color: var(--accent);
}

.preset-name {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--ink-primary);
}

.preset-sub {
  font-size: 11.5px;
  color: var(--ink-secondary);
  margin-top: 2px;
}
</style>

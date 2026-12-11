<template>
  <el-dialog v-model="visible" title="一键导出预设尺寸" width="460px" @close="emit('close')">
    <el-form label-position="top">
      <el-form-item label="目标场景尺寸">
        <el-radio-group v-model="preset" class="preset-group">
          <el-radio-button value="WALLPAPER_9_16">手机壁纸 (9:16)</el-radio-button>
          <el-radio-button value="AVATAR_FRAME_1_1">头像框 (1:1)</el-radio-button>
          <el-radio-button value="SOCIAL_3_4">社交配图 (3:4)</el-radio-button>
          <el-radio-button value="SOCIAL_1_1">社交配图 (1:1)</el-radio-button>
        </el-radio-group>
      </el-form-item>

      <el-form-item v-if="preset === 'AVATAR_FRAME_1_1'" label="头像框样式">
        <el-select v-model="frameStyle" style="width: 100%">
          <el-option label="经典鎏金 (CLASSIC_GOLD)" value="CLASSIC_GOLD" />
          <el-option label="霓虹流光 (NEON_GLOW)" value="NEON_GLOW" />
          <el-option label="极简纯白 (MINIMAL_WHITE)" value="MINIMAL_WHITE" />
        </el-select>
      </el-form-item>
    </el-form>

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
import { extractErrorMessage } from '@/api/client'
import type { ExportPreset, FrameStyle } from '@/types/api'

const props = defineProps<{
  modelValue: boolean
  workId: number | null
  workTitle?: string
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
  (e: 'close'): void
}>()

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
  if (!props.workId) return
  exporting.value = true
  try {
    const blob = await exportWorkBinary(props.workId, preset.value, frameStyle.value)
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    const baseName = (props.workTitle || `work-${props.workId}`).replace(/\s+/g, '_')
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
.preset-group {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
</style>

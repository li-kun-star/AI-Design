<template>
  <div class="studio-page">
    <el-row :gutter="20">
      <el-col :xs="24" :lg="10">
        <el-card shadow="never">
          <template #header>
            <div class="card-header">
              <span>AI 图像风格迁移</span>
              <el-tag type="info">每次消耗 2 点数</el-tag>
            </div>
          </template>

          <el-form label-position="top">
            <el-form-item label="1. 上传原始图片 (JPG / PNG / WEBP，<= 10 MB)">
              <input
                ref="fileInputRef"
                type="file"
                accept="image/jpeg,image/png,image/webp"
                class="file-input"
                @change="onFileSelected"
              />
              <div v-if="previewUrl" class="preview-box">
                <img :src="previewUrl" alt="原图预览" />
              </div>
            </el-form-item>

            <el-form-item label="2. 选择艺术风格模板">
              <div class="style-grid">
                <div
                  v-for="style in styles"
                  :key="style.id"
                  class="style-item"
                  :class="{ active: selectedStyleId === style.id }"
                  @click="selectedStyleId = style.id"
                >
                  <img :src="style.coverImageUrl" :alt="style.name" />
                  <span>{{ style.name }}</span>
                </div>
              </div>
            </el-form-item>

            <el-form-item label="3. 作品标题（可选）">
              <el-input v-model="workTitle" maxlength="100" placeholder="例如：霓虹城市夜景" />
            </el-form-item>

            <div class="action-row">
              <el-button
                type="primary"
                :loading="transferring"
                :disabled="!selectedFile || !selectedStyleId"
                @click="handleStyleTransfer"
              >
                生成风格化作品 (2 点数)
              </el-button>
              <el-button
                :loading="advising"
                :disabled="!selectedFile && !resultWork"
                @click="handleDesignAdvice"
              >
                智能配色与构图建议 (1 点数)
              </el-button>
            </div>
          </el-form>
        </el-card>
      </el-col>

      <el-col :xs="24" :lg="14">
        <el-card shadow="never">
          <template #header>
            <div class="card-header">
              <span>生成预览与智能设计助手</span>
              <el-button v-if="resultWork" type="success" size="small" @click="exportOpen = true">
                一键导出尺寸 / 头像框
              </el-button>
            </div>
          </template>

          <div v-if="resultWork" class="result-section">
            <div class="compare-grid">
              <div class="compare-pane">
                <span class="pane-label">原图</span>
                <img :src="resultWork.sourceImageUrl || previewUrl" alt="原图" />
              </div>
              <div class="compare-pane">
                <span class="pane-label">风格迁移结果 · {{ resultWork.styleName }}</span>
                <img :src="resultWork.imageUrl || ''" alt="生成结果" />
              </div>
            </div>
          </div>
          <el-empty v-else description="上传图片并选择风格模板，即可开始创作" />

          <el-divider v-if="advice" />
          <div v-if="advice" class="advice-panel">
            <h4>AI 智能配色方案</h4>
            <div class="swatch-list">
              <div v-for="c in advice.colors" :key="c.hex + c.role" class="swatch-card">
                <div class="swatch-color" :style="{ backgroundColor: c.hex }" />
                <div class="swatch-meta">
                  <strong>{{ c.hex }}</strong>
                  <el-tag size="small">{{ c.role }}</el-tag>
                  <p>{{ c.usage }}</p>
                </div>
              </div>
            </div>

            <h4>构图改进建议</h4>
            <ul class="tips-list">
              <li v-for="(tip, idx) in advice.compositionTips" :key="idx">{{ tip }}</li>
            </ul>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <ExportModal
      v-model="exportOpen"
      :work-id="resultWork?.id ?? null"
      :work-title="resultWork?.title"
    />
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchEnabledStyles, requestDesignAdvice, runStyleTransfer } from '@/api/studio'
import { extractErrorMessage } from '@/api/client'
import { useCreatorAuthStore } from '@/stores/creatorAuth'
import { validateImageUpload } from '@/utils/uploadValidation'
import ExportModal from '@/components/ExportModal.vue'
import type { DesignAdviceResponse, StyleTemplate, WorkItem } from '@/types/api'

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

onMounted(async () => {
  try {
    styles.value = await fetchEnabledStyles()
    if (styles.value.length > 0) {
      selectedStyleId.value = styles.value[0].id
    }
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '加载风格模板失败'))
  }
})

function onFileSelected(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return

  const check = validateImageUpload(file)
  if (!check.valid) {
    ElMessage.error(check.reason || '图片格式或大小不符合要求')
    input.value = ''
    selectedFile.value = null
    previewUrl.value = ''
    return
  }

  selectedFile.value = file
  previewUrl.value = URL.createObjectURL(file)
}

async function handleStyleTransfer() {
  if (!selectedFile.value || !selectedStyleId.value) return
  transferring.value = true
  try {
    const res = await runStyleTransfer(selectedFile.value, selectedStyleId.value, workTitle.value)
    resultWork.value = res.work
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
</script>

<style scoped>
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-weight: 600;
}
.file-input {
  width: 100%;
}
.preview-box {
  margin-top: 12px;
  border-radius: 8px;
  overflow: hidden;
  border: 1px solid #e2e8f0;
  max-height: 220px;
  display: flex;
  justify-content: center;
  background: #f8fafc;
}
.preview-box img {
  max-height: 220px;
  max-width: 100%;
  object-fit: contain;
}
.style-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(110px, 1fr));
  gap: 10px;
  width: 100%;
}
.style-item {
  border: 2px solid #e2e8f0;
  border-radius: 8px;
  overflow: hidden;
  cursor: pointer;
  text-align: center;
  padding-bottom: 6px;
  transition: border-color 0.2s;
}
.style-item.active {
  border-color: #4f46e5;
  background: #eef2ff;
}
.style-item img {
  width: 100%;
  height: 70px;
  object-fit: cover;
  display: block;
}
.style-item span {
  font-size: 12px;
  font-weight: 500;
}
.action-row {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}
.compare-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
}
.compare-pane {
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 10px;
  background: #f8fafc;
}
.compare-pane img {
  width: 100%;
  max-height: 360px;
  object-fit: contain;
  display: block;
  margin-top: 8px;
}
.pane-label {
  font-size: 12px;
  color: #475569;
  font-weight: 600;
}
.advice-panel h4 {
  margin: 12px 0 8px;
}
.swatch-list {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(170px, 1fr));
  gap: 10px;
}
.swatch-card {
  display: flex;
  gap: 10px;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 8px;
  align-items: center;
}
.swatch-color {
  width: 36px;
  height: 36px;
  border-radius: 6px;
  flex-shrink: 0;
  border: 1px solid rgba(0, 0, 0, 0.08);
}
.swatch-meta p {
  margin: 4px 0 0;
  font-size: 12px;
  color: #64748b;
}
.tips-list {
  padding-left: 18px;
  color: #334155;
  line-height: 1.7;
}
</style>

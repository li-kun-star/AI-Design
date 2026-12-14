<template>
  <div class="my-works-page">
    <div class="apple-page-header">
      <div>
        <h1 class="apple-page-title">我的作品</h1>
        <p class="apple-page-desc">管理所有在工作台保存的 AI 图像、白板快照与创意文案，支持导出预设尺寸与画廊投稿。</p>
      </div>
      <div class="apple-segmented">
        <button
          v-for="opt in filterOptions"
          :key="opt.value"
          type="button"
          :class="{ active: filterType === opt.value }"
          @click="selectFilter(opt.value)"
        >
          {{ opt.label }}
        </button>
      </div>
    </div>

    <div v-loading="loading" class="works-wrap">
      <div v-if="works.length > 0" class="works-grid">
        <article v-for="work in works" :key="work.id" class="work-card">
          <div v-if="work.workType !== 'CREATIVE_TEXT' && work.imageUrl" class="work-thumb">
            <img :src="work.imageUrl" :alt="work.title" />
          </div>
          <div v-else class="work-text-preview">
            <span class="apple-pill apple-pill-neutral type-badge">
              {{ work.textCategory === 'STORY' ? '创意故事' : '社媒文案' }}
            </span>
            <p>{{ work.textContent }}</p>
          </div>

          <div class="work-info">
            <div class="work-title-row">
              <strong class="work-title">{{ work.title }}</strong>
              <span class="apple-pill" :class="statusPillClass(work.reviewStatus)">
                <span class="status-dot" :class="statusDotClass(work.reviewStatus)" />
                {{ statusLabel(work.reviewStatus) }}
              </span>
            </div>

            <div v-if="work.reviewStatus === 'REJECTED' && work.rejectReason" class="reject-banner">
              驳回原因：{{ work.rejectReason }}
            </div>

            <div class="work-actions">
              <button
                v-if="work.workType !== 'CREATIVE_TEXT'"
                type="button"
                class="apple-btn apple-btn-xs apple-btn-secondary"
                @click="openExport(work)"
              >
                导出尺寸
              </button>
              <span v-else />

              <button
                v-if="work.reviewStatus === 'PRIVATE' || work.reviewStatus === 'REJECTED'"
                type="button"
                class="apple-btn apple-btn-xs apple-btn-primary"
                @click="handlePublish(work)"
              >
                {{ work.reviewStatus === 'REJECTED' ? '重新投稿' : '投稿到画廊' }}
              </button>
              <span v-else class="work-date tabular">
                {{ new Date(work.createdAt).toLocaleDateString() }}
              </span>
            </div>
          </div>
        </article>
      </div>

      <el-empty v-else-if="!loading" description="暂无作品，快去创意工坊试试吧" />
    </div>

    <ExportModal
      v-model="exportOpen"
      :work-id="selectedWork?.id ?? null"
      :work-title="selectedWork?.title"
    />
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchMyWorks, publishWork } from '@/api/works'
import { extractErrorMessage } from '@/api/client'
import ExportModal from '@/components/ExportModal.vue'
import type { ReviewStatus, WorkItem, WorkType } from '@/types/api'

const filterOptions: Array<{ value: '' | WorkType; label: string }> = [
  { value: '', label: '全部' },
  { value: 'STYLE_IMAGE', label: 'AI 图像' },
  { value: 'WHITEBOARD_IMAGE', label: '白板快照' },
  { value: 'CREATIVE_TEXT', label: '创意文本' }
]

const loading = ref(false)
const works = ref<WorkItem[]>([])
const filterType = ref<'' | WorkType>('')
const exportOpen = ref(false)
const selectedWork = ref<WorkItem | null>(null)

onMounted(loadWorks)

function selectFilter(val: '' | WorkType) {
  if (filterType.value === val) return
  filterType.value = val
  loadWorks()
}

async function loadWorks() {
  loading.value = true
  try {
    works.value = await fetchMyWorks(filterType.value || undefined)
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '加载作品列表失败'))
  } finally {
    loading.value = false
  }
}

function openExport(work: WorkItem) {
  selectedWork.value = work
  exportOpen.value = true
}

async function handlePublish(work: WorkItem) {
  try {
    const updated = await publishWork(work.id)
    const idx = works.value.findIndex((item) => item.id === work.id)
    if (idx !== -1) {
      works.value[idx] = updated
    }
    ElMessage.success('已提交画廊审核')
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '投稿失败'))
  }
}

function statusLabel(status: ReviewStatus): string {
  const labels: Record<ReviewStatus, string> = {
    PRIVATE: '仅自己可见',
    PENDING: '审核中',
    APPROVED: '已发布',
    REJECTED: '已驳回'
  }
  return labels[status]
}

function statusPillClass(status: ReviewStatus): string {
  const map: Record<ReviewStatus, string> = {
    PRIVATE: 'apple-pill-neutral',
    PENDING: 'apple-pill-amber',
    APPROVED: 'apple-pill-green',
    REJECTED: 'apple-pill-red'
  }
  return map[status]
}

function statusDotClass(status: ReviewStatus): string {
  const map: Record<ReviewStatus, string> = {
    PRIVATE: 'dot-gray',
    PENDING: 'dot-amber',
    APPROVED: 'dot-green',
    REJECTED: 'dot-red'
  }
  return map[status]
}
</script>

<style scoped>
.works-wrap {
  min-height: 220px;
}

.works-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 18px;
}

.work-card {
  background: var(--bg-surface);
  border-radius: 18px;
  box-shadow: var(--shadow-card);
  overflow: hidden;
  display: flex;
  flex-direction: column;
  transition: transform 0.25s var(--ease-apple), box-shadow 0.25s var(--ease-apple);
}

.work-card:hover {
  transform: translateY(-2px);
  box-shadow: var(--shadow-card-hover);
}

.work-thumb {
  aspect-ratio: 4 / 3;
  background: var(--bg-surface-secondary);
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
}

.work-thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.work-text-preview {
  aspect-ratio: 4 / 3;
  background: linear-gradient(180deg, #fafafc 0%, #f2f2f7 100%);
  padding: 18px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  border-bottom: 1px solid var(--border-hairline);
  overflow: hidden;
}

.type-badge {
  align-self: flex-start;
}

.work-text-preview p {
  margin: 10px 0 0;
  font-size: 13px;
  line-height: 1.65;
  color: var(--ink-secondary);
  display: -webkit-box;
  -webkit-line-clamp: 4;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.work-info {
  padding: 15px 16px 16px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  flex: 1;
}

.work-title-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.work-title {
  font-size: 15px;
  font-weight: 600;
  letter-spacing: -0.015em;
  color: var(--ink-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.reject-banner {
  font-size: 12px;
  color: var(--ios-red);
  background: var(--ios-red-soft);
  padding: 7px 10px;
  border-radius: 9px;
  line-height: 1.45;
}

.work-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-top: 10px;
  margin-top: auto;
  border-top: 1px solid var(--border-hairline);
}

.work-date {
  font-size: 12px;
  color: var(--ink-tertiary);
}

@media (max-width: 960px) {
  .works-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}

@media (max-width: 600px) {
  .works-grid {
    grid-template-columns: 1fr;
  }
}
</style>

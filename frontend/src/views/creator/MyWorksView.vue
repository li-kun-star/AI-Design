<template>
  <div class="my-works-page">
    <div class="toolbar">
      <h2>我的作品</h2>
      <el-radio-group v-model="filterType" @change="loadWorks">
        <el-radio-button value="">全部</el-radio-button>
        <el-radio-button value="STYLE_IMAGE">风格图像</el-radio-button>
        <el-radio-button value="WHITEBOARD_IMAGE">白板快照</el-radio-button>
        <el-radio-button value="CREATIVE_TEXT">创意文本</el-radio-button>
      </el-radio-group>
    </div>

    <el-row v-loading="loading" :gutter="16">
      <el-col v-for="work in works" :key="work.id" :xs="24" :sm="12" :md="8">
        <el-card shadow="hover" class="work-card">
          <div v-if="work.workType !== 'CREATIVE_TEXT' && work.imageUrl" class="work-thumb">
            <img :src="work.imageUrl" :alt="work.title" />
          </div>
          <div v-else class="work-text-preview">
            <el-tag size="small" type="info">{{ work.textCategory === 'STORY' ? '创意故事' : '社媒文案' }}</el-tag>
            <p>{{ work.textContent }}</p>
          </div>

          <div class="work-info">
            <div class="work-title-row">
              <strong>{{ work.title }}</strong>
              <el-tag :type="statusTagType(work.reviewStatus)" size="small">
                {{ statusLabel(work.reviewStatus) }}
              </el-tag>
            </div>
            <p v-if="work.reviewStatus === 'REJECTED' && work.rejectReason" class="reject-tip">
              驳回原因：{{ work.rejectReason }}
            </p>
            <div class="work-actions">
              <el-button
                v-if="work.workType !== 'CREATIVE_TEXT'"
                size="small"
                @click="openExport(work)"
              >
                导出尺寸
              </el-button>
              <el-button
                v-if="work.reviewStatus === 'PRIVATE' || work.reviewStatus === 'REJECTED'"
                size="small"
                type="primary"
                @click="handlePublish(work)"
              >
                {{ work.reviewStatus === 'REJECTED' ? '重新投稿' : '投稿到画廊' }}
              </el-button>
            </div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-empty v-if="!loading && works.length === 0" description="暂无作品，快去创意工坊试试吧" />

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

const loading = ref(false)
const works = ref<WorkItem[]>([])
const filterType = ref<'' | WorkType>('')
const exportOpen = ref(false)
const selectedWork = ref<WorkItem | null>(null)

onMounted(loadWorks)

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

function statusTagType(status: ReviewStatus): 'info' | 'warning' | 'success' | 'danger' {
  const types: Record<ReviewStatus, 'info' | 'warning' | 'success' | 'danger'> = {
    PRIVATE: 'info',
    PENDING: 'warning',
    APPROVED: 'success',
    REJECTED: 'danger'
  }
  return types[status]
}
</script>

<style scoped>
.toolbar {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
}
.toolbar h2 {
  margin: 0;
}
.work-card {
  margin-bottom: 16px;
}
.work-thumb {
  height: 200px;
  background: #f8fafc;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  border-radius: 6px;
}
.work-thumb img {
  max-width: 100%;
  max-height: 100%;
  object-fit: cover;
}
.work-text-preview {
  height: 200px;
  background: #f8fafc;
  border-radius: 6px;
  padding: 12px;
  overflow: hidden;
}
.work-text-preview p {
  margin: 8px 0 0;
  font-size: 13px;
  line-height: 1.6;
  color: #334155;
  display: -webkit-box;
  -webkit-line-clamp: 6;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.work-info {
  margin-top: 12px;
}
.work-title-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}
.reject-tip {
  color: #dc2626;
  font-size: 12px;
  margin: 8px 0 0;
}
.work-actions {
  display: flex;
  gap: 8px;
  margin-top: 12px;
}
</style>

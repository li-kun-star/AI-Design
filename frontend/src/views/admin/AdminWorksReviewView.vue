<template>
  <div class="admin-works-page">
    <div class="toolbar">
      <el-radio-group v-model="reviewStatus" @change="loadWorks">
        <el-radio-button value="PENDING">待审核</el-radio-button>
        <el-radio-button value="APPROVED">已通过</el-radio-button>
        <el-radio-button value="REJECTED">已驳回</el-radio-button>
      </el-radio-group>
      <el-button @click="loadWorks">刷新</el-button>
    </div>

    <el-card shadow="never">
      <el-table v-loading="loading" :data="works" stripe @row-click="openDetail">
        <el-table-column label="预览" width="96">
          <template #default="{ row }">
            <div class="thumb">
              <img v-if="row.workType !== 'CREATIVE_TEXT' && row.imageUrl" :src="row.imageUrl" :alt="row.title" />
              <span v-else class="text-thumb">文本</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="title" label="标题" min-width="180" />
        <el-table-column prop="authorNickname" label="作者" min-width="120" />
        <el-table-column label="类型" width="120">
          <template #default="{ row }">{{ workTypeLabel(row.workType) }}</template>
        </el-table-column>
        <el-table-column label="提交时间" min-width="180">
          <template #default="{ row }">{{ new Date(row.createdAt).toLocaleString() }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.reviewStatus)" size="small">
              {{ statusLabel(row.reviewStatus) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="reviewStatus === 'PENDING'" label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button size="small" type="success" @click.stop="handleApprove(row)">通过</el-button>
            <el-button size="small" type="danger" plain @click.stop="handleReject(row)">驳回</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && works.length === 0" :description="emptyText" />
    </el-card>

    <el-dialog v-model="detailOpen" :title="activeWork?.title || '作品详情'" width="560px">
      <template v-if="activeWork">
        <div v-if="activeWork.workType !== 'CREATIVE_TEXT' && activeWork.imageUrl" class="detail-image">
          <img :src="activeWork.imageUrl" :alt="activeWork.title" />
        </div>
        <div v-else class="detail-text">{{ activeWork.textContent }}</div>
        <p class="detail-meta">
          作者：{{ activeWork.authorNickname }} · 类型：{{ workTypeLabel(activeWork.workType) }}
          <span v-if="activeWork.styleName"> · 风格：{{ activeWork.styleName }}</span>
          <span v-if="activeWork.keywords"> · 关键词：{{ activeWork.keywords }}</span>
        </p>
        <p v-if="activeWork.rejectReason" class="reject-reason">驳回原因：{{ activeWork.rejectReason }}</p>
      </template>
      <template #footer>
        <template v-if="activeWork && activeWork.reviewStatus === 'PENDING'">
          <el-button type="success" @click="handleApprove(activeWork)">通过</el-button>
          <el-button type="danger" plain @click="handleReject(activeWork)">驳回</el-button>
        </template>
        <el-button @click="detailOpen = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { fetchAdminWorks, reviewAdminWork } from '@/api/admin'
import { extractErrorMessage, isSessionExpiredError } from '@/api/client'
import type { ReviewStatus, WorkItem, WorkType } from '@/types/api'

const reviewStatus = ref<ReviewStatus>('PENDING')
const works = ref<WorkItem[]>([])
const loading = ref(false)
const detailOpen = ref(false)
const activeWork = ref<WorkItem | null>(null)

const emptyText = computed(() => {
  const labels: Record<string, string> = {
    PENDING: '暂无待审核作品',
    APPROVED: '暂无已通过作品',
    REJECTED: '暂无已驳回作品'
  }
  return labels[reviewStatus.value]
})

onMounted(loadWorks)

async function loadWorks() {
  loading.value = true
  try {
    works.value = await fetchAdminWorks(reviewStatus.value)
  } catch (err) {
    if (!isSessionExpiredError(err)) {
      ElMessage.error(extractErrorMessage(err, '加载审核列表失败'))
    }
  } finally {
    loading.value = false
  }
}

function openDetail(work: WorkItem) {
  activeWork.value = work
  detailOpen.value = true
}

async function handleApprove(work: WorkItem) {
  try {
    await ElMessageBox.confirm(`确定通过作品「${work.title}」并在灵感画廊公开展示吗？`, '审核通过', {
      type: 'success',
      confirmButtonText: '通过',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }

  try {
    await reviewAdminWork(work.id, 'APPROVED')
    ElMessage.success('作品已通过审核')
    detailOpen.value = false
    await loadWorks()
  } catch (err) {
    if (!isSessionExpiredError(err)) {
      ElMessage.error(extractErrorMessage(err, '审核操作失败'))
    }
  }
}

async function handleReject(work: WorkItem) {
  let reason = ''
  try {
    const result = await ElMessageBox.prompt('请填写驳回原因（1-200 字），作者将看到该说明', '驳回作品', {
      type: 'warning',
      confirmButtonText: '确认驳回',
      cancelButtonText: '取消',
      inputType: 'textarea',
      inputPlaceholder: '例如：画面内容不符合社区公开规范',
      inputValidator: (value: string) => {
        const trimmed = (value || '').trim()
        if (!trimmed) {
          return '驳回原因不能为空'
        }
        if (trimmed.length > 200) {
          return '驳回原因不能超过 200 字'
        }
        return true
      }
    })
    reason = result.value.trim()
  } catch {
    return
  }

  try {
    await reviewAdminWork(work.id, 'REJECTED', reason)
    ElMessage.success('作品已驳回')
    detailOpen.value = false
    await loadWorks()
  } catch (err) {
    if (!isSessionExpiredError(err)) {
      ElMessage.error(extractErrorMessage(err, '审核操作失败'))
    }
  }
}

function workTypeLabel(workType: WorkType): string {
  const labels: Record<WorkType, string> = {
    STYLE_IMAGE: '风格图像',
    WHITEBOARD_IMAGE: '白板快照',
    CREATIVE_TEXT: '创意文本'
  }
  return labels[workType]
}

function statusLabel(status: ReviewStatus): string {
  const labels: Record<ReviewStatus, string> = {
    PRIVATE: '私有',
    PENDING: '待审核',
    APPROVED: '已通过',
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
  margin-bottom: 16px;
}
.thumb {
  width: 64px;
  height: 64px;
  border-radius: 6px;
  overflow: hidden;
  background: #f1f5f9;
  display: flex;
  align-items: center;
  justify-content: center;
}
.thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.text-thumb {
  font-size: 12px;
  color: #64748b;
}
.detail-image img {
  width: 100%;
  max-height: 360px;
  object-fit: contain;
  background: #f8fafc;
  border-radius: 8px;
}
.detail-text {
  background: #f8fafc;
  padding: 14px;
  border-radius: 8px;
  line-height: 1.7;
  white-space: pre-wrap;
  max-height: 360px;
  overflow: auto;
}
.detail-meta {
  margin: 12px 0 0;
  font-size: 13px;
  color: #475569;
}
.reject-reason {
  margin-top: 8px;
  color: #dc2626;
  font-size: 13px;
}
</style>

<template>
  <div class="admin-works-page">
    <div class="apple-page-header">
      <div>
        <h1 class="apple-page-title">作品审核</h1>
        <p class="apple-page-desc">审核创作者投稿至灵感画廊的图像、白板快照与文本作品。</p>
      </div>
      <div class="toolbar-actions">
        <div class="apple-segmented">
          <button
            v-for="opt in statusOptions"
            :key="opt.value"
            type="button"
            :class="{ active: reviewStatus === opt.value }"
            @click="selectStatus(opt.value)"
          >
            {{ opt.label }}
          </button>
        </div>
        <button type="button" class="apple-btn apple-btn-sm apple-btn-outline" @click="loadWorks">
          刷新列表
        </button>
      </div>
    </div>

    <div class="apple-card-table">
      <el-table v-loading="loading" :data="works" stripe class="clickable-table" @row-click="openDetail">
        <el-table-column label="预览" width="94">
          <template #default="{ row }">
            <div class="thumb">
              <img v-if="row.workType !== 'CREATIVE_TEXT' && row.imageUrl" :src="row.imageUrl" :alt="row.title" />
              <span v-else class="text-thumb">文本</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="title" label="标题" min-width="180">
          <template #default="{ row }">
            <strong>{{ row.title }}</strong>
          </template>
        </el-table-column>
        <el-table-column prop="authorNickname" label="作者" min-width="120" />
        <el-table-column label="类型" width="120">
          <template #default="{ row }">
            <span class="apple-pill apple-pill-neutral">{{ workTypeLabel(row.workType) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="提交时间" min-width="180">
          <template #default="{ row }">
            <span class="tabular muted-text">{{ new Date(row.createdAt).toLocaleString() }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <span class="apple-pill" :class="statusPillClass(row.reviewStatus)">
              <span class="status-dot" :class="statusDotClass(row.reviewStatus)" />
              {{ statusLabel(row.reviewStatus) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column v-if="reviewStatus === 'PENDING'" label="操作" width="160" fixed="right" align="right">
          <template #default="{ row }">
            <button
              type="button"
              class="apple-btn apple-btn-xs apple-btn-success-soft"
              @click.stop="handleApprove(row)"
            >
              通过
            </button>
            <button
              type="button"
              class="apple-btn apple-btn-xs apple-btn-danger-soft"
              style="margin-left: 6px"
              @click.stop="handleReject(row)"
            >
              驳回
            </button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && works.length === 0" :description="emptyText" />
    </div>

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
        <div v-if="activeWork.rejectReason" class="reject-reason">
          驳回原因：{{ activeWork.rejectReason }}
        </div>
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

const statusOptions: Array<{ value: ReviewStatus; label: string }> = [
  { value: 'PENDING', label: '待审核' },
  { value: 'APPROVED', label: '已通过' },
  { value: 'REJECTED', label: '已驳回' }
]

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

function selectStatus(val: ReviewStatus) {
  if (reviewStatus.value === val) return
  reviewStatus.value = val
  loadWorks()
}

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
.toolbar-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.clickable-table :deep(tbody tr) {
  cursor: pointer;
}

.thumb {
  width: 58px;
  height: 42px;
  border-radius: 8px;
  overflow: hidden;
  background: var(--bg-surface-secondary);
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
  font-size: 11px;
  color: var(--ink-secondary);
}

.muted-text {
  color: var(--ink-secondary);
}

.detail-image {
  border-radius: 14px;
  overflow: hidden;
  background: var(--bg-surface-secondary);
  border: 1px solid var(--border-hairline);
}

.detail-image img {
  width: 100%;
  max-height: 360px;
  object-fit: contain;
  display: block;
}

.detail-text {
  background: var(--bg-surface-tertiary);
  border: 1px solid var(--border-hairline);
  padding: 16px;
  border-radius: 14px;
  line-height: 1.75;
  white-space: pre-wrap;
  max-height: 360px;
  overflow: auto;
}

.detail-meta {
  margin: 14px 0 0;
  font-size: 13px;
  color: var(--ink-secondary);
}

.reject-reason {
  margin-top: 10px;
  color: var(--ios-red);
  background: var(--ios-red-soft);
  padding: 8px 12px;
  border-radius: 10px;
  font-size: 13px;
}
</style>

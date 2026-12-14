<template>
  <div class="gallery-page">
    <div class="apple-page-header">
      <div>
        <h1 class="apple-page-title">灵感画廊</h1>
        <p class="apple-page-desc">探索创作者社区公开的风格视觉作品、协作白板与创意文本。</p>
      </div>
      <div class="gallery-toolbar">
        <div class="apple-segmented">
          <button
            v-for="opt in categoryOptions"
            :key="opt.value"
            type="button"
            :class="{ active: category === opt.value }"
            @click="selectCategory(opt.value)"
          >
            {{ opt.label }}
          </button>
        </div>

        <div class="apple-segmented">
          <button
            v-for="opt in sortOptions"
            :key="opt.value"
            type="button"
            :class="{ active: sort === opt.value }"
            @click="selectSort(opt.value)"
          >
            {{ opt.label }}
          </button>
        </div>
      </div>
    </div>

    <div v-loading="loading" class="gallery-grid-wrap">
      <div v-if="items.length > 0" class="works-grid">
        <WorkCard
          v-for="work in items"
          :key="work.id"
          :work="work"
          @select="openDetail"
          @like="handleLike"
        />
      </div>
      <el-empty v-else-if="!loading" description="画廊暂无公开作品" />
    </div>

    <div v-if="totalElements > pageSize" class="pagination-wrap">
      <el-pagination
        v-model:current-page="currentPage"
        :page-size="pageSize"
        :total="totalElements"
        layout="prev, pager, next"
        @current-change="loadWorks"
      />
    </div>

    <el-drawer v-model="drawerOpen" :title="activeWork?.title || '作品详情'" size="470px">
      <template v-if="activeWork">
        <div v-if="activeWork.workType !== 'CREATIVE_TEXT' && activeWork.imageUrl" class="detail-image">
          <img :src="activeWork.imageUrl" :alt="activeWork.title" />
        </div>
        <div v-else class="detail-text">
          <p>{{ activeWork.textContent }}</p>
        </div>

        <div class="detail-meta">
          <div class="drawer-author">
            <span class="avatar-circle">{{ (activeWork.authorNickname || '创').slice(0, 1) }}</span>
            <div>
              <div class="author-name">{{ activeWork.authorNickname }}</div>
              <div class="author-sub">
                {{ activeWork.styleName || (activeWork.textCategory === 'STORY' ? '创意故事' : '社媒文案') }}
              </div>
            </div>
          </div>

          <div class="drawer-actions">
            <button
              type="button"
              class="apple-btn apple-btn-sm"
              :class="activeWork.likedByMe ? 'apple-btn-danger-soft' : 'apple-btn-secondary'"
              @click="handleLike(activeWork)"
            >
              {{ activeWork.likedByMe ? '♥ 已赞' : '♡ 点赞' }} ({{ activeWork.likeCount }})
            </button>
            <button
              type="button"
              class="apple-btn apple-btn-sm apple-btn-tinted"
              @click="inspireInWorkspace(activeWork)"
            >
              以此为灵感去创作
            </button>
          </div>
        </div>

        <div class="comments-section">
          <h4>评论 ({{ comments.length }})</h4>

          <div class="comment-input-box">
            <el-input
              v-model="commentDraft"
              type="textarea"
              :rows="2"
              maxlength="300"
              show-word-limit
              placeholder="写下你的创意评价（1-300 字）"
            />
            <div class="comment-submit-row">
              <el-button type="primary" size="small" :loading="commentSubmitting" @click="submitComment">
                发表评论
              </el-button>
            </div>
          </div>

          <div class="comment-list">
            <div v-for="c in comments" :key="c.id" class="comment-item">
              <div class="comment-author">
                <strong>{{ c.authorNickname }}</strong>
                <span class="tabular">{{ new Date(c.createdAt).toLocaleString() }}</span>
              </div>
              <p>{{ c.content }}</p>
            </div>
            <el-empty v-if="comments.length === 0" description="暂无评论，抢个沙发吧" :image-size="60" />
          </div>
        </div>
      </template>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  createWorkComment,
  fetchGalleryWorks,
  fetchWorkComments,
  toggleGalleryLike,
  type GalleryCategory,
  type GallerySort
} from '@/api/gallery'
import { extractErrorMessage } from '@/api/client'
import { useCreatorAuthStore } from '@/stores/creatorAuth'
import WorkCard from '@/components/WorkCard.vue'
import type { WorkComment, WorkItem } from '@/types/api'

const router = useRouter()
const auth = useCreatorAuthStore()

const categoryOptions: Array<{ value: GalleryCategory; label: string }> = [
  { value: 'ALL', label: '全部作品' },
  { value: 'IMAGE', label: '图像作品' },
  { value: 'TEXT', label: '创意文本' }
]

const sortOptions: Array<{ value: GallerySort; label: string }> = [
  { value: 'LATEST', label: '最新发布' },
  { value: 'MOST_LIKED', label: '最多点赞' }
]

const category = ref<GalleryCategory>('ALL')
const sort = ref<GallerySort>('LATEST')
const currentPage = ref(1)
const pageSize = 12
const totalElements = ref(0)
const items = ref<WorkItem[]>([])
const loading = ref(false)

const drawerOpen = ref(false)
const activeWork = ref<WorkItem | null>(null)
const comments = ref<WorkComment[]>([])
const commentDraft = ref('')
const commentSubmitting = ref(false)

onMounted(loadWorks)

function selectCategory(val: GalleryCategory) {
  if (category.value === val) return
  category.value = val
  resetAndLoad()
}

function selectSort(val: GallerySort) {
  if (sort.value === val) return
  sort.value = val
  resetAndLoad()
}

function resetAndLoad() {
  currentPage.value = 1
  loadWorks()
}

async function loadWorks() {
  loading.value = true
  try {
    const res = await fetchGalleryWorks({
      category: category.value,
      sort: sort.value,
      page: currentPage.value - 1,
      size: pageSize
    })
    items.value = res.items
    totalElements.value = res.totalElements
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '加载画廊失败'))
  } finally {
    loading.value = false
  }
}

async function openDetail(work: WorkItem) {
  activeWork.value = work
  drawerOpen.value = true
  try {
    comments.value = await fetchWorkComments(work.id)
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '加载评论失败'))
  }
}

async function handleLike(work: WorkItem) {
  if (!auth.isAuthenticated) {
    ElMessage.warning('请先登录后再点赞')
    router.push('/login')
    return
  }
  try {
    const res = await toggleGalleryLike(work.id)
    work.likedByMe = res.liked
    work.likeCount = res.likeCount
    const listItem = items.value.find((i) => i.id === work.id)
    if (listItem) {
      listItem.likedByMe = res.liked
      listItem.likeCount = res.likeCount
    }
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '点赞失败'))
  }
}

async function submitComment() {
  if (!activeWork.value) return
  if (!auth.isAuthenticated) {
    ElMessage.warning('请先登录后再发表评论')
    router.push('/login')
    return
  }
  const text = commentDraft.value.trim()
  if (!text) {
    ElMessage.warning('请输入评论内容')
    return
  }
  commentSubmitting.value = true
  try {
    const created = await createWorkComment(activeWork.value.id, text)
    comments.value.push(created)
    activeWork.value.commentCount += 1
    const listItem = items.value.find((i) => i.id === activeWork.value?.id)
    if (listItem) {
      listItem.commentCount = activeWork.value.commentCount
    }
    commentDraft.value = ''
    ElMessage.success('评论成功')
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '评论失败'))
  } finally {
    commentSubmitting.value = false
  }
}

function inspireInWorkspace(work: WorkItem) {
  const query: Record<string, string> = {}
  if (work.workType === 'CREATIVE_TEXT') {
    query.inspirePreset = 'COPYWRITING'
    query.inspirePrompt = `参考画廊作品《${work.title}》的创作方向${
      work.keywords ? `（关键词：${work.keywords}）` : ''
    }，帮我一起构思一篇新的原创文案`
  } else {
    query.inspirePreset = 'IMAGE'
    if (work.styleTemplateId) {
      query.inspireStyleId = String(work.styleTemplateId)
    }
    query.inspirePrompt = `参考画廊作品《${work.title}》${
      work.styleName ? `的「${work.styleName}」视觉风格` : '的视觉氛围'
    }，我想创作一张新的原创设计图，先一起讨论一下画面方案`
  }
  drawerOpen.value = false
  router.push({ path: '/workspace', query })
}
</script>

<style scoped>
.gallery-toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
}

.gallery-grid-wrap {
  min-height: 220px;
}

.works-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 18px;
}

.pagination-wrap {
  display: flex;
  justify-content: center;
  margin-top: 28px;
}

.detail-image {
  border-radius: 16px;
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
  padding: 18px;
  border-radius: 16px;
  line-height: 1.8;
  font-size: 14.5px;
  white-space: pre-wrap;
}

.detail-text p {
  margin: 0;
}

.detail-meta {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  margin-top: 16px;
  padding-bottom: 16px;
  border-bottom: 1px solid var(--border-hairline);
}

.drawer-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.drawer-author {
  display: flex;
  align-items: center;
  gap: 10px;
}

.author-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--ink-primary);
}

.author-sub {
  font-size: 12px;
  color: var(--ink-tertiary);
  margin-top: 2px;
}

.comments-section {
  margin-top: 18px;
}

.comments-section h4 {
  margin: 0 0 12px;
  font-size: 14px;
  font-weight: 600;
}

.comment-input-box {
  margin-bottom: 18px;
}

.comment-submit-row {
  display: flex;
  justify-content: flex-end;
  margin-top: 8px;
}

.comment-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.comment-item {
  padding: 12px 14px;
  background: var(--bg-surface-tertiary);
  border-radius: 13px;
  border: 1px solid var(--border-hairline);
}

.comment-author {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  color: var(--ink-secondary);
}

.comment-author strong {
  color: var(--ink-primary);
}

.comment-item p {
  margin: 6px 0 0;
  font-size: 13.5px;
  line-height: 1.55;
  color: var(--ink-primary);
}

@media (max-width: 1080px) {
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

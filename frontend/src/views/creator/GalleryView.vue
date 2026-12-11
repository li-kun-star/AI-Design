<template>
  <div class="gallery-page">
    <div class="gallery-toolbar">
      <el-radio-group v-model="category" @change="resetAndLoad">
        <el-radio-button value="ALL">全部作品</el-radio-button>
        <el-radio-button value="IMAGE">图像作品</el-radio-button>
        <el-radio-button value="TEXT">创意文本</el-radio-button>
      </el-radio-group>

      <el-radio-group v-model="sort" @change="resetAndLoad">
        <el-radio-button value="LATEST">最新发布</el-radio-button>
        <el-radio-button value="MOST_LIKED">最多点赞</el-radio-button>
      </el-radio-group>
    </div>

    <el-row v-loading="loading" :gutter="16">
      <el-col v-for="work in items" :key="work.id" :xs="24" :sm="12" :md="8" :lg="6">
        <WorkCard :work="work" @select="openDetail" @like="handleLike" />
      </el-col>
    </el-row>

    <el-empty v-if="!loading && items.length === 0" description="画廊暂无公开作品" />

    <div v-if="totalElements > pageSize" class="pagination-wrap">
      <el-pagination
        v-model:current-page="currentPage"
        :page-size="pageSize"
        :total="totalElements"
        layout="prev, pager, next"
        @current-change="loadWorks"
      />
    </div>

    <el-drawer v-model="drawerOpen" :title="activeWork?.title || '作品详情'" size="460px">
      <template v-if="activeWork">
        <div v-if="activeWork.workType !== 'CREATIVE_TEXT' && activeWork.imageUrl" class="detail-image">
          <img :src="activeWork.imageUrl" :alt="activeWork.title" />
        </div>
        <div v-else class="detail-text">
          <p>{{ activeWork.textContent }}</p>
        </div>

        <div class="detail-meta">
          <span>作者：{{ activeWork.authorNickname }}</span>
          <el-button
            size="small"
            :type="activeWork.likedByMe ? 'danger' : 'default'"
            plain
            @click="handleLike(activeWork)"
          >
            {{ activeWork.likedByMe ? '已点赞' : '点赞' }} ({{ activeWork.likeCount }})
          </el-button>
        </div>

        <el-divider />
        <h4>评论 ({{ comments.length }})</h4>

        <div class="comment-input-box">
          <el-input
            v-model="commentDraft"
            type="textarea"
            :rows="2"
            maxlength="300"
            show-word-limit
            placeholder="写下你的创意评价（1-300字）"
          />
          <el-button
            type="primary"
            size="small"
            :loading="commentSubmitting"
            style="margin-top: 8px"
            @click="submitComment"
          >
            发表评论
          </el-button>
        </div>

        <div class="comment-list">
          <div v-for="c in comments" :key="c.id" class="comment-item">
            <div class="comment-author">
              <strong>{{ c.authorNickname }}</strong>
              <span>{{ new Date(c.createdAt).toLocaleString() }}</span>
            </div>
            <p>{{ c.content }}</p>
          </div>
          <el-empty v-if="comments.length === 0" description="暂无评论，抢个沙发吧" :image-size="60" />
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
</script>

<style scoped>
.gallery-toolbar {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 20px;
}
.pagination-wrap {
  display: flex;
  justify-content: center;
  margin-top: 20px;
}
.detail-image img {
  width: 100%;
  border-radius: 8px;
  max-height: 360px;
  object-fit: contain;
  background: #f8fafc;
}
.detail-text {
  background: #f8fafc;
  padding: 14px;
  border-radius: 8px;
  line-height: 1.7;
  white-space: pre-wrap;
}
.detail-meta {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 12px;
  font-size: 13px;
  color: #475569;
}
.comment-input-box {
  margin-bottom: 16px;
}
.comment-item {
  border-bottom: 1px solid #f1f5f9;
  padding: 10px 0;
}
.comment-author {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  color: #64748b;
}
.comment-item p {
  margin: 6px 0 0;
  font-size: 14px;
  color: #1e293b;
}
</style>

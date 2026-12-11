<template>
  <el-card shadow="hover" class="gallery-work-card" @click="emit('select', work)">
    <div v-if="work.workType !== 'CREATIVE_TEXT' && work.imageUrl" class="card-media">
      <img :src="work.imageUrl" :alt="work.title" />
    </div>
    <div v-else class="card-text-box">
      <el-tag size="small" type="info">{{ work.textCategory === 'STORY' ? '创意故事' : '社媒文案' }}</el-tag>
      <p>{{ work.textContent }}</p>
    </div>

    <div class="card-body">
      <div class="card-title">{{ work.title }}</div>
      <div class="card-meta">
        <span>作者：{{ work.authorNickname }}</span>
        <span v-if="work.styleName" class="style-pill">{{ work.styleName }}</span>
      </div>
      <div class="card-stats" @click.stop>
        <el-button
          size="small"
          :type="work.likedByMe ? 'danger' : 'default'"
          plain
          @click="emit('like', work)"
        >
          {{ work.likedByMe ? '已赞' : '点赞' }} ({{ work.likeCount }})
        </el-button>
        <span class="comment-count">评论 {{ work.commentCount }}</span>
      </div>
    </div>
  </el-card>
</template>

<script setup lang="ts">
import type { WorkItem } from '@/types/api'

defineProps<{
  work: WorkItem
}>()

const emit = defineEmits<{
  (e: 'select', work: WorkItem): void
  (e: 'like', work: WorkItem): void
}>()
</script>

<style scoped>
.gallery-work-card {
  cursor: pointer;
  margin-bottom: 16px;
}
.card-media {
  height: 210px;
  border-radius: 6px;
  overflow: hidden;
  background: #f8fafc;
  display: flex;
  align-items: center;
  justify-content: center;
}
.card-media img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.card-text-box {
  height: 210px;
  padding: 12px;
  border-radius: 6px;
  background: #f8fafc;
  overflow: hidden;
}
.card-text-box p {
  margin: 8px 0 0;
  font-size: 13px;
  line-height: 1.6;
  color: #334155;
  display: -webkit-box;
  -webkit-line-clamp: 6;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.card-body {
  margin-top: 12px;
}
.card-title {
  font-weight: 600;
  font-size: 15px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.card-meta {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 6px;
  font-size: 12px;
  color: #64748b;
}
.style-pill {
  background: #eef2ff;
  color: #4f46e5;
  padding: 2px 6px;
  border-radius: 4px;
}
.card-stats {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 10px;
}
.comment-count {
  font-size: 12px;
  color: #64748b;
}
</style>

<template>
  <article class="gallery-work-card" @click="emit('select', work)">
    <div v-if="work.workType !== 'CREATIVE_TEXT' && work.imageUrl" class="card-media">
      <img :src="work.imageUrl" :alt="work.title" />
    </div>
    <div v-else class="card-text-box">
      <span class="apple-pill apple-pill-neutral type-badge">
        {{ work.textCategory === 'STORY' ? '创意故事' : '社媒文案' }}
      </span>
      <p>{{ work.textContent }}</p>
    </div>

    <div class="card-body">
      <div class="card-title">{{ work.title }}</div>
      <div class="card-meta">
        <span class="author-row">
          <span class="mini-avatar">{{ (work.authorNickname || '创').slice(0, 1) }}</span>
          <span>{{ work.authorNickname }}</span>
        </span>
        <span v-if="work.styleName" class="apple-pill apple-pill-blue style-pill">{{ work.styleName }}</span>
      </div>
      <div class="card-stats" @click.stop>
        <button
          type="button"
          class="like-btn"
          :class="{ liked: work.likedByMe }"
          @click="emit('like', work)"
        >
          <span>{{ work.likedByMe ? '♥' : '♡' }}</span>
          <span class="tabular">{{ work.likeCount }}</span>
        </button>
        <span class="comment-count tabular">评论 {{ work.commentCount }}</span>
      </div>
    </div>
  </article>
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
  background: var(--bg-surface);
  border-radius: 18px;
  box-shadow: var(--shadow-card);
  overflow: hidden;
  cursor: pointer;
  display: flex;
  flex-direction: column;
  transition: transform 0.25s var(--ease-apple), box-shadow 0.25s var(--ease-apple);
}

.gallery-work-card:hover {
  transform: translateY(-3px);
  box-shadow: var(--shadow-card-hover);
}

.card-media {
  aspect-ratio: 4 / 3;
  background: var(--bg-surface-secondary);
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
}

.card-media img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  transition: transform 0.4s var(--ease-apple);
}

.gallery-work-card:hover .card-media img {
  transform: scale(1.03);
}

.card-text-box {
  aspect-ratio: 4 / 3;
  padding: 18px;
  background: linear-gradient(180deg, #fafafc 0%, #f2f2f7 100%);
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  border-bottom: 1px solid var(--border-hairline);
  overflow: hidden;
}

.type-badge {
  align-self: flex-start;
}

.card-text-box p {
  margin: 10px 0 0;
  font-size: 13px;
  line-height: 1.65;
  color: var(--ink-secondary);
  display: -webkit-box;
  -webkit-line-clamp: 4;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.card-body {
  padding: 14px 16px 15px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  flex: 1;
}

.card-title {
  font-weight: 600;
  font-size: 15px;
  letter-spacing: -0.015em;
  color: var(--ink-primary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.card-meta {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: var(--ink-secondary);
}

.author-row {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.mini-avatar {
  width: 18px;
  height: 18px;
  border-radius: 50%;
  background: var(--bg-surface-secondary);
  color: var(--ink-primary);
  font-size: 10px;
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.style-pill {
  padding: 2px 8px;
  font-size: 11px;
}

.card-stats {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding-top: 10px;
  margin-top: auto;
  border-top: 1px solid var(--border-hairline);
}

.like-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  border: none;
  background: transparent;
  padding: 4px 8px;
  margin-left: -8px;
  border-radius: var(--radius-pill);
  font-size: 12.5px;
  font-weight: 500;
  color: var(--ink-secondary);
  cursor: pointer;
  transition: all 0.18s var(--ease-apple);
}

.like-btn:hover {
  background: rgba(0, 0, 0, 0.045);
  color: var(--ink-primary);
}

.like-btn.liked {
  color: var(--ios-red);
  background: var(--ios-red-soft);
}

.comment-count {
  font-size: 12px;
  color: var(--ink-tertiary);
}
</style>

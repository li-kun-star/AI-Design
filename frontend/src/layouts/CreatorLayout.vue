<template>
  <div class="creator-shell">
    <header class="creator-header">
      <div class="header-inner">
        <div class="brand" @click="router.push('/studio')">
          <div class="brand-squircle">
            <svg
              width="16"
              height="16"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="2"
              stroke-linecap="round"
              stroke-linejoin="round"
            >
              <path d="M12 3l2.6 6.4L21 12l-6.4 2.6L12 21l-2.6-6.4L3 12l6.4-2.6L12 3z" />
            </svg>
          </div>
          <span class="brand-title">AI-Design</span>
        </div>

        <nav class="nav-links" aria-label="主导航">
          <button
            v-for="item in navItems"
            :key="item.path"
            type="button"
            class="nav-link"
            :class="{ active: activeMenu === item.path }"
            @click="router.push(item.path)"
          >
            {{ item.label }}
          </button>
        </nav>

        <div class="header-right">
          <template v-if="auth.isAuthenticated && auth.user">
            <button
              type="button"
              class="credit-chip tabular"
              title="查看余额与充值"
              @click="router.push('/recharge')"
            >
              <svg class="spark-icon" width="14" height="14" viewBox="0 0 24 24" fill="currentColor">
                <path d="M12 2l2.4 7.2L22 12l-7.6 2.8L12 22l-2.4-7.2L2 12l7.6-2.8L12 2z" />
              </svg>
              <span>{{ auth.user.credits }} 点数</span>
            </button>
            <div class="user-chip">
              <span class="avatar-circle">{{ avatarInitial }}</span>
              <span class="nickname">{{ auth.user.nickname }}</span>
            </div>
            <button type="button" class="apple-btn apple-btn-xs apple-btn-ghost" @click="handleLogout">
              退出
            </button>
          </template>
          <template v-else>
            <button
              type="button"
              class="apple-btn apple-btn-sm apple-btn-primary"
              @click="router.push('/login')"
            >
              登录 / 注册
            </button>
          </template>
        </div>
      </div>
    </header>

    <main class="creator-main">
      <router-view />
    </main>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useCreatorAuthStore } from '@/stores/creatorAuth'

const route = useRoute()
const router = useRouter()
const auth = useCreatorAuthStore()

const navItems = [
  { path: '/studio', label: '风格迁移工坊' },
  { path: '/text-workshop', label: '文本创意坊' },
  { path: '/whiteboard', label: '协作白板' },
  { path: '/gallery', label: '灵感画廊' },
  { path: '/works', label: '我的作品' },
  { path: '/recharge', label: '额度充值' }
]

const activeMenu = computed(() => route.path)

const avatarInitial = computed(() => {
  const name = auth.user?.nickname || auth.user?.username || '创'
  return name.slice(0, 1).toUpperCase()
})

onMounted(() => {
  if (auth.isAuthenticated && !auth.user) {
    auth.fetchProfile()
  }
})

function handleLogout() {
  auth.clearSession()
  router.push('/login')
}
</script>

<style scoped>
.creator-shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  background: var(--bg-page);
}

.creator-header {
  position: sticky;
  top: 0;
  z-index: 100;
  height: 58px;
  background: var(--bg-glass);
  backdrop-filter: saturate(180%) blur(20px);
  -webkit-backdrop-filter: saturate(180%) blur(20px);
  border-bottom: 1px solid var(--border-hairline);
}

.header-inner {
  max-width: 1260px;
  height: 100%;
  margin: 0 auto;
  padding: 0 28px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
  user-select: none;
  flex-shrink: 0;
}

.brand-squircle {
  width: 30px;
  height: 30px;
  border-radius: 8.5px;
  background: var(--ink-primary);
  color: #ffffff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 2px 6px rgba(0, 0, 0, 0.14);
}

.brand-title {
  font-size: 16px;
  font-weight: 600;
  letter-spacing: -0.02em;
  color: var(--ink-primary);
}

.nav-links {
  display: flex;
  align-items: center;
  gap: 4px;
  overflow-x: auto;
  scrollbar-width: none;
}

.nav-links::-webkit-scrollbar {
  display: none;
}

.nav-link {
  border: none;
  background: transparent;
  padding: 7px 13px;
  border-radius: var(--radius-pill);
  font-size: 13.5px;
  font-weight: 500;
  color: var(--ink-secondary);
  cursor: pointer;
  white-space: nowrap;
  transition: all 0.18s var(--ease-apple);
}

.nav-link:hover {
  color: var(--ink-primary);
  background: rgba(0, 0, 0, 0.04);
}

.nav-link.active {
  color: var(--ink-primary);
  background: rgba(0, 0, 0, 0.068);
  font-weight: 600;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}

.credit-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  border: none;
  padding: 5px 12px;
  border-radius: var(--radius-pill);
  background: var(--bg-surface);
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.06), inset 0 0 0 1px var(--border-hairline);
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-primary);
  cursor: pointer;
  transition: all 0.18s var(--ease-apple);
}

.credit-chip:hover {
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.09), inset 0 0 0 1px rgba(0, 0, 0, 0.1);
}

.spark-icon {
  color: var(--accent);
}

.nickname {
  max-width: 96px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.creator-main {
  max-width: 1220px;
  width: 100%;
  margin: 0 auto;
  padding: 32px 28px 56px;
  flex: 1;
}

@media (max-width: 900px) {
  .header-inner {
    padding: 0 16px;
    gap: 12px;
  }
  .nickname {
    display: none;
  }
  .creator-main {
    padding: 24px 16px 40px;
  }
}
</style>

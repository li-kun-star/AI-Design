<template>
  <div class="admin-shell">
    <aside class="admin-aside">
      <div class="admin-brand">
        <div class="brand-squircle">
          <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
            <path d="M12 3l2.6 6.4L21 12l-6.4 2.6L12 21l-2.6-6.4L3 12l6.4-2.6L12 3z" />
          </svg>
        </div>
        <div>
          <div class="brand-name">AI-Design</div>
          <div class="brand-sub">运营管理中心</div>
        </div>
      </div>

      <div class="sidebar-label">数据与治理</div>
      <nav class="admin-nav">
        <button
          v-for="item in navItems"
          :key="item.path"
          type="button"
          class="admin-nav-btn"
          :class="{ active: route.path === item.path }"
          @click="router.push(item.path)"
        >
          <span class="nav-left">
            <svg
              v-if="item.icon === 'dashboard'"
              class="nav-icon"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="1.8"
            >
              <rect x="3" y="3" width="7" height="7" rx="1.5" />
              <rect x="14" y="3" width="7" height="7" rx="1.5" />
              <rect x="3" y="14" width="7" height="7" rx="1.5" />
              <rect x="14" y="14" width="7" height="7" rx="1.5" />
            </svg>
            <svg
              v-else-if="item.icon === 'users'"
              class="nav-icon"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="1.8"
            >
              <path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2" />
              <circle cx="9" cy="7" r="4" />
              <path d="M23 21v-2a4 4 0 0 0-3-3.87" />
              <path d="M16 3.13a4 4 0 0 1 0 7.75" />
            </svg>
            <svg
              v-else-if="item.icon === 'works'"
              class="nav-icon"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="1.8"
            >
              <path d="M9 11l3 3L22 4" />
              <path d="M21 12v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h11" />
            </svg>
            <svg
              v-else-if="item.icon === 'styles'"
              class="nav-icon"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="1.8"
            >
              <circle cx="13.5" cy="6.5" r="2.5" />
              <circle cx="17.5" cy="10.5" r="2.5" />
              <circle cx="8.5" cy="7.5" r="2.5" />
              <circle cx="6.5" cy="12.5" r="2.5" />
              <path d="M12 22C6.5 22 2 17.5 2 12S6.5 2 12 2s10 4.5 10 10c0 1.7-1.3 3-3 3h-2.5c-1.4 0-2.5 1.1-2.5 2.5 0 .7.3 1.3.7 1.8.5.5.8 1.2.8 1.9 0 .5-.4.8-1 .8z" />
            </svg>
            <svg
              v-else
              class="nav-icon"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="1.8"
            >
              <rect x="2" y="5" width="20" height="14" rx="2" />
              <line x1="2" y1="10" x2="22" y2="10" />
            </svg>
            <span>{{ item.label }}</span>
          </span>
        </button>
      </nav>

      <div class="sidebar-footer">
        <button type="button" class="admin-nav-btn" @click="router.push('/gallery')">
          <span class="nav-left">
            <svg class="nav-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
              <path d="M15 3h4a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-4" />
              <polyline points="10 17 15 12 10 7" />
              <line x1="15" y1="12" x2="3" y2="12" />
            </svg>
            <span>前往创作者端</span>
          </span>
        </button>
      </div>
    </aside>

    <div class="admin-content-shell">
      <header class="admin-header">
        <span class="header-title">{{ currentTitle }}</span>
        <div class="header-actions">
          <div class="user-chip">
            <span class="avatar-circle admin-avatar">A</span>
            <span class="admin-name">{{ adminAuth.username || 'admin' }}</span>
          </div>
          <button type="button" class="apple-btn apple-btn-xs apple-btn-secondary" @click="handleLogout">
            退出登录
          </button>
        </div>
      </header>
      <main class="admin-main">
        <router-view />
      </main>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAdminAuthStore } from '@/stores/adminAuth'

const route = useRoute()
const router = useRouter()
const adminAuth = useAdminAuthStore()

const navItems = [
  { path: '/admin/dashboard', label: '运营监控看板', icon: 'dashboard' },
  { path: '/admin/users', label: '用户管理', icon: 'users' },
  { path: '/admin/works', label: '作品审核', icon: 'works' },
  { path: '/admin/styles', label: '风格模板', icon: 'styles' },
  { path: '/admin/orders', label: '充值订单', icon: 'orders' }
] as const

const currentTitle = computed(() => {
  const match = navItems.find((item) => item.path === route.path)
  return match?.label || '运营管理中心'
})

function handleLogout() {
  adminAuth.clearSession()
  router.push('/admin/login')
}
</script>

<style scoped>
.admin-shell {
  min-height: 100vh;
  display: flex;
  background: var(--bg-page);
}

.admin-aside {
  width: 244px;
  flex-shrink: 0;
  background: #f5f5f7;
  border-right: 1px solid var(--border-hairline);
  padding: 20px 14px;
  display: flex;
  flex-direction: column;
}

.admin-brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 4px 10px 18px;
  margin-bottom: 6px;
  border-bottom: 1px solid var(--border-hairline);
}

.brand-squircle {
  width: 28px;
  height: 28px;
  border-radius: 8px;
  background: var(--ink-primary);
  color: #ffffff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.brand-name {
  font-size: 14.5px;
  font-weight: 600;
  color: var(--ink-primary);
  line-height: 1.2;
}

.brand-sub {
  font-size: 11px;
  color: var(--ink-tertiary);
}

.sidebar-label {
  font-size: 11px;
  font-weight: 600;
  color: var(--ink-tertiary);
  letter-spacing: 0.04em;
  padding: 10px 12px 6px;
}

.admin-nav {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.admin-nav-btn {
  width: 100%;
  border: none;
  background: transparent;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 9px 12px;
  border-radius: 10px;
  font-size: 13.5px;
  font-weight: 500;
  color: var(--ink-secondary);
  cursor: pointer;
  transition: all 0.16s var(--ease-apple);
}

.nav-left {
  display: inline-flex;
  align-items: center;
  gap: 9px;
}

.nav-icon {
  width: 16px;
  height: 16px;
  flex-shrink: 0;
}

.admin-nav-btn:hover {
  background: rgba(0, 0, 0, 0.04);
  color: var(--ink-primary);
}

.admin-nav-btn.active {
  background: var(--bg-surface);
  color: var(--accent);
  font-weight: 600;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06), 0 0 0 1px rgba(0, 0, 0, 0.04);
}

.sidebar-footer {
  margin-top: auto;
  padding-top: 14px;
  border-top: 1px solid var(--border-hairline);
}

.admin-content-shell {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  background: #fafafc;
}

.admin-header {
  position: sticky;
  top: 0;
  z-index: 50;
  height: 58px;
  padding: 0 28px;
  background: var(--bg-glass);
  backdrop-filter: saturate(180%) blur(18px);
  -webkit-backdrop-filter: saturate(180%) blur(18px);
  border-bottom: 1px solid var(--border-hairline);
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.header-title {
  font-weight: 600;
  font-size: 15px;
  color: var(--ink-primary);
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.admin-avatar {
  background: var(--accent);
}

.admin-name {
  font-size: 13px;
  color: var(--ink-primary);
}

.admin-main {
  padding: 28px;
  flex: 1;
  max-width: 1240px;
  width: 100%;
  margin: 0 auto;
}

@media (max-width: 820px) {
  .admin-shell {
    flex-direction: column;
  }
  .admin-aside {
    width: 100%;
    border-right: none;
    border-bottom: 1px solid var(--border-hairline);
  }
  .admin-nav {
    flex-direction: row;
    overflow-x: auto;
  }
  .admin-nav-btn {
    width: auto;
    white-space: nowrap;
  }
  .sidebar-footer {
    display: none;
  }
  .admin-main {
    padding: 20px 16px;
  }
}
</style>

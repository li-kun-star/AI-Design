<template>
  <el-container class="creator-shell">
    <el-header class="creator-header">
      <div class="brand" @click="router.push('/studio')">
        <span class="brand-badge">AI</span>
        <span class="brand-title">AI-Design 创意工坊</span>
      </div>

      <el-menu
        mode="horizontal"
        :default-active="activeMenu"
        :ellipsis="false"
        router
        class="nav-menu"
      >
        <el-menu-item index="/studio">风格迁移工坊</el-menu-item>
        <el-menu-item index="/text-workshop">文本创意坊</el-menu-item>
        <el-menu-item index="/whiteboard">协作白板</el-menu-item>
        <el-menu-item index="/gallery">灵感画廊</el-menu-item>
        <el-menu-item index="/works">我的作品</el-menu-item>
        <el-menu-item index="/recharge">额度充值</el-menu-item>
      </el-menu>

      <div class="header-right">
        <template v-if="auth.isAuthenticated && auth.user">
          <el-tag type="warning" effect="light" round class="credit-tag" @click="router.push('/recharge')">
            点数：{{ auth.user.credits }}
          </el-tag>
          <span class="nickname">{{ auth.user.nickname }}</span>
          <el-button size="small" plain @click="handleLogout">退出</el-button>
        </template>
        <template v-else>
          <el-button type="primary" size="small" @click="router.push('/login')">登录 / 注册</el-button>
        </template>
      </div>
    </el-header>

    <el-main class="creator-main">
      <router-view />
    </el-main>
  </el-container>
</template>

<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useCreatorAuthStore } from '@/stores/creatorAuth'

const route = useRoute()
const router = useRouter()
const auth = useCreatorAuthStore()

const activeMenu = computed(() => route.path)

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
}
.creator-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #ffffff;
  border-bottom: 1px solid #e2e8f0;
  padding: 0 24px;
  height: 64px;
}
.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
  font-weight: 700;
  font-size: 18px;
  color: #0f172a;
}
.brand-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border-radius: 8px;
  background: linear-gradient(135deg, #6366f1, #06b6d4);
  color: #fff;
  font-size: 14px;
}
.nav-menu {
  flex: 1;
  margin: 0 24px;
  border-bottom: none;
}
.header-right {
  display: flex;
  align-items: center;
  gap: 12px;
}
.credit-tag {
  cursor: pointer;
  font-weight: 600;
}
.nickname {
  font-size: 14px;
  color: #334155;
}
.creator-main {
  max-width: 1280px;
  width: 100%;
  margin: 0 auto;
  padding: 24px;
}
</style>

<template>
  <el-container class="admin-shell">
    <el-aside width="220px" class="admin-aside">
      <div class="admin-brand">AI-Design 管理后台</div>
      <el-menu
        :default-active="route.path"
        background-color="#0f172a"
        text-color="#cbd5e1"
        active-text-color="#38bdf8"
        router
        class="admin-menu"
      >
        <el-menu-item index="/admin/dashboard">运营监控看板</el-menu-item>
        <el-menu-item index="/admin/users">用户管理</el-menu-item>
        <el-menu-item index="/admin/works">作品审核</el-menu-item>
        <el-menu-item index="/admin/styles">风格模板</el-menu-item>
        <el-menu-item index="/admin/orders">充值订单</el-menu-item>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="admin-header">
        <span class="header-title">运营管理中心</span>
        <div class="header-actions">
          <span class="admin-name">管理员：{{ adminAuth.username }}</span>
          <el-button size="small" plain @click="handleLogout">退出登录</el-button>
        </div>
      </el-header>
      <el-main class="admin-main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup lang="ts">
import { useRoute, useRouter } from 'vue-router'
import { useAdminAuthStore } from '@/stores/adminAuth'

const route = useRoute()
const router = useRouter()
const adminAuth = useAdminAuthStore()

function handleLogout() {
  adminAuth.clearSession()
  router.push('/admin/login')
}
</script>

<style scoped>
.admin-shell {
  min-height: 100vh;
}
.admin-aside {
  background: #0f172a;
  color: #fff;
}
.admin-brand {
  height: 64px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
  font-size: 16px;
  border-bottom: 1px solid #1e293b;
}
.admin-menu {
  border-right: none;
}
.admin-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #ffffff;
  border-bottom: 1px solid #e2e8f0;
  height: 64px;
  padding: 0 24px;
}
.header-title {
  font-weight: 600;
  font-size: 16px;
}
.header-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}
.admin-name {
  font-size: 14px;
  color: #475569;
}
.admin-main {
  padding: 24px;
}
</style>

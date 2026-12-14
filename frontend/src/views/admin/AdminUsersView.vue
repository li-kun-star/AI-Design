<template>
  <div class="admin-users-page">
    <div class="apple-page-header">
      <div>
        <h1 class="apple-page-title">用户管理</h1>
        <p class="apple-page-desc">查看创作者账号、点数余额并按需启用或禁用异常账号。</p>
      </div>
    </div>

    <div class="filter-bar">
      <el-input
        v-model="keyword"
        placeholder="搜索账号或昵称"
        clearable
        class="search-input"
        @keyup.enter="loadUsers"
      />
      <div class="apple-segmented">
        <button
          v-for="opt in statusOptions"
          :key="opt.value"
          type="button"
          :class="{ active: statusFilter === opt.value }"
          @click="selectStatus(opt.value)"
        >
          {{ opt.label }}
        </button>
      </div>
      <el-button type="primary" @click="loadUsers">查询</el-button>
      <el-button @click="resetFilters">重置</el-button>
    </div>

    <div class="apple-card-table">
      <el-table v-loading="loading" :data="users" stripe>
        <el-table-column prop="id" label="ID" width="84">
          <template #default="{ row }">
            <span class="tabular muted-text">#{{ row.id }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="username" label="账号" min-width="140">
          <template #default="{ row }">
            <strong>{{ row.username }}</strong>
          </template>
        </el-table-column>
        <el-table-column prop="nickname" label="昵称" min-width="140" />
        <el-table-column prop="credits" label="剩余点数" width="110">
          <template #default="{ row }">
            <strong class="tabular">{{ row.credits }}</strong>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="115">
          <template #default="{ row }">
            <span class="apple-pill" :class="row.status === 'ACTIVE' ? 'apple-pill-green' : 'apple-pill-red'">
              <span class="status-dot" :class="row.status === 'ACTIVE' ? 'dot-green' : 'dot-red'" />
              {{ row.status === 'ACTIVE' ? '正常' : '已禁用' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="注册时间" min-width="180">
          <template #default="{ row }">
            <span class="tabular muted-text">{{ new Date(row.createdAt).toLocaleString() }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="120" fixed="right" align="right">
          <template #default="{ row }">
            <button
              type="button"
              class="apple-btn apple-btn-xs"
              :class="row.status === 'ACTIVE' ? 'apple-btn-danger-soft' : 'apple-btn-success-soft'"
              @click="toggleStatus(row)"
            >
              {{ row.status === 'ACTIVE' ? '禁用' : '启用' }}
            </button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && users.length === 0" description="没有匹配的用户" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { fetchAdminUsers, updateAdminUserStatus } from '@/api/admin'
import { extractErrorMessage, isSessionExpiredError } from '@/api/client'
import type { AccountStatus, UserProfile } from '@/types/api'

const statusOptions: Array<{ value: AccountStatus | ''; label: string }> = [
  { value: '', label: '全部状态' },
  { value: 'ACTIVE', label: '正常' },
  { value: 'DISABLED', label: '已禁用' }
]

const loading = ref(false)
const users = ref<UserProfile[]>([])
const keyword = ref('')
const statusFilter = ref<AccountStatus | ''>('')

onMounted(loadUsers)

function selectStatus(val: AccountStatus | '') {
  if (statusFilter.value === val) return
  statusFilter.value = val
  loadUsers()
}

async function loadUsers() {
  loading.value = true
  try {
    users.value = await fetchAdminUsers({ keyword: keyword.value, status: statusFilter.value })
  } catch (err) {
    if (!isSessionExpiredError(err)) {
      ElMessage.error(extractErrorMessage(err, '加载用户列表失败'))
    }
  } finally {
    loading.value = false
  }
}

function resetFilters() {
  keyword.value = ''
  statusFilter.value = ''
  loadUsers()
}

async function toggleStatus(user: UserProfile) {
  const nextStatus: AccountStatus = user.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  const actionLabel = nextStatus === 'DISABLED' ? '禁用' : '启用'
  try {
    await ElMessageBox.confirm(
      `确定要${actionLabel}用户「${user.nickname || user.username}」吗？`,
      `${actionLabel}确认`,
      { type: 'warning', confirmButtonText: '确认', cancelButtonText: '取消' }
    )
  } catch {
    return
  }

  try {
    const updated = await updateAdminUserStatus(user.id, nextStatus)
    const index = users.value.findIndex((item) => item.id === user.id)
    if (index !== -1) {
      users.value[index] = updated
    }
    ElMessage.success(`已${actionLabel}该用户`)
  } catch (err) {
    if (!isSessionExpiredError(err)) {
      ElMessage.error(extractErrorMessage(err, `${actionLabel}用户失败`))
    }
  }
}
</script>

<style scoped>
.filter-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 18px;
}

.search-input {
  width: 240px;
}

.search-input :deep(.el-input__wrapper) {
  background-color: var(--bg-surface) !important;
  border: 1px solid var(--border-hairline) !important;
}

.muted-text {
  color: var(--ink-secondary);
}
</style>

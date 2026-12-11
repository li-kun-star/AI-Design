<template>
  <div class="admin-users-page">
    <el-card shadow="never" class="filter-card">
      <div class="filter-row">
        <el-input
          v-model="keyword"
          placeholder="搜索账号或昵称"
          clearable
          style="width: 240px"
          @keyup.enter="loadUsers"
        />
        <el-select v-model="statusFilter" placeholder="账号状态" clearable style="width: 160px">
          <el-option label="正常" value="ACTIVE" />
          <el-option label="已禁用" value="DISABLED" />
        </el-select>
        <el-button type="primary" @click="loadUsers">查询</el-button>
        <el-button @click="resetFilters">重置</el-button>
      </div>
    </el-card>

    <el-card shadow="never">
      <el-table v-loading="loading" :data="users" stripe>
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="username" label="账号" min-width="140" />
        <el-table-column prop="nickname" label="昵称" min-width="140" />
        <el-table-column prop="credits" label="剩余点数" width="110" />
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'danger'" size="small">
              {{ row.status === 'ACTIVE' ? '正常' : '已禁用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="注册时间" min-width="180">
          <template #default="{ row }">{{ new Date(row.createdAt).toLocaleString() }}</template>
        </el-table-column>
        <el-table-column label="操作" width="140" fixed="right">
          <template #default="{ row }">
            <el-button
              size="small"
              :type="row.status === 'ACTIVE' ? 'danger' : 'success'"
              plain
              @click="toggleStatus(row)"
            >
              {{ row.status === 'ACTIVE' ? '禁用' : '启用' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && users.length === 0" description="没有匹配的用户" />
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { fetchAdminUsers, updateAdminUserStatus } from '@/api/admin'
import { extractErrorMessage, isSessionExpiredError } from '@/api/client'
import type { AccountStatus, UserProfile } from '@/types/api'

const loading = ref(false)
const users = ref<UserProfile[]>([])
const keyword = ref('')
const statusFilter = ref<AccountStatus | ''>('')

onMounted(loadUsers)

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
.filter-card {
  margin-bottom: 16px;
}
.filter-row {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}
</style>

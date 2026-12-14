<template>
  <div class="admin-orders-page">
    <div class="apple-page-header">
      <div>
        <h1 class="apple-page-title">充值订单</h1>
        <p class="apple-page-desc">按订单号、用户账号、支付状态与日期范围检索平台充值交易明细。</p>
      </div>
    </div>

    <div class="filter-bar">
      <el-input v-model="filters.orderNo" placeholder="订单号" clearable class="filter-input" />
      <el-input v-model="filters.username" placeholder="用户账号" clearable class="filter-input-sm" />
      <div class="apple-segmented">
        <button
          v-for="opt in statusOptions"
          :key="opt.value"
          type="button"
          :class="{ active: filters.status === opt.value }"
          @click="selectStatus(opt.value)"
        >
          {{ opt.label }}
        </button>
      </div>
      <el-date-picker
        v-model="dateRange"
        type="daterange"
        value-format="YYYY-MM-DD"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        class="date-picker"
      />
      <el-button type="primary" @click="loadOrders">查询</el-button>
      <el-button @click="resetFilters">重置</el-button>
    </div>

    <div class="apple-card-table">
      <el-table v-loading="loading" :data="orders" stripe>
        <el-table-column prop="orderNo" label="订单号" min-width="200">
          <template #default="{ row }">
            <span class="mono-text tabular">{{ row.orderNo }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="username" label="用户账号" min-width="130" />
        <el-table-column prop="packageName" label="套餐" min-width="130">
          <template #default="{ row }">
            <strong>{{ row.packageName }}</strong>
          </template>
        </el-table-column>
        <el-table-column label="金额" width="100">
          <template #default="{ row }">
            <strong class="tabular">¥{{ (row.amountCents / 100).toFixed(2) }}</strong>
          </template>
        </el-table-column>
        <el-table-column prop="credits" label="点数" width="90">
          <template #default="{ row }">
            <span class="tabular">{{ row.credits }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <span class="apple-pill" :class="statusPillClass(row.status)">
              <span class="status-dot" :class="statusDotClass(row.status)" />
              {{ statusLabel(row.status) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" min-width="175">
          <template #default="{ row }">
            <span class="tabular muted-text">{{ new Date(row.createdAt).toLocaleString() }}</span>
          </template>
        </el-table-column>
        <el-table-column label="支付时间" min-width="175">
          <template #default="{ row }">
            <span class="tabular muted-text">
              {{ row.paidAt ? new Date(row.paidAt).toLocaleString() : '—' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="tradeNo" label="支付流水号" min-width="180">
          <template #default="{ row }">
            <span class="mono-text muted-text tabular">{{ row.tradeNo || '—' }}</span>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && orders.length === 0" description="没有匹配的订单" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchAdminOrders } from '@/api/admin'
import { extractErrorMessage, isSessionExpiredError } from '@/api/client'
import type { OrderStatus, RechargeOrder } from '@/types/api'

const statusOptions: Array<{ value: OrderStatus | ''; label: string }> = [
  { value: '', label: '全部' },
  { value: 'PAID', label: '已支付' },
  { value: 'PENDING', label: '待支付' },
  { value: 'CANCELLED', label: '已取消' }
]

const loading = ref(false)
const orders = ref<RechargeOrder[]>([])
const dateRange = ref<[string, string] | null>(null)

const filters = reactive<{
  orderNo: string
  username: string
  status: OrderStatus | ''
}>({
  orderNo: '',
  username: '',
  status: ''
})

onMounted(loadOrders)

function selectStatus(val: OrderStatus | '') {
  if (filters.status === val) return
  filters.status = val
  loadOrders()
}

async function loadOrders() {
  loading.value = true
  try {
    orders.value = await fetchAdminOrders({
      orderNo: filters.orderNo,
      username: filters.username,
      status: filters.status,
      startDate: dateRange.value?.[0],
      endDate: dateRange.value?.[1]
    })
  } catch (err) {
    if (!isSessionExpiredError(err)) {
      ElMessage.error(extractErrorMessage(err, '加载订单列表失败'))
    }
  } finally {
    loading.value = false
  }
}

function resetFilters() {
  filters.orderNo = ''
  filters.username = ''
  filters.status = ''
  dateRange.value = null
  loadOrders()
}

function statusLabel(status: OrderStatus): string {
  const labels: Record<OrderStatus, string> = {
    PENDING: '待支付',
    PAID: '已支付',
    CANCELLED: '已取消'
  }
  return labels[status]
}

function statusPillClass(status: OrderStatus): string {
  const map: Record<OrderStatus, string> = {
    PENDING: 'apple-pill-amber',
    PAID: 'apple-pill-green',
    CANCELLED: 'apple-pill-neutral'
  }
  return map[status]
}

function statusDotClass(status: OrderStatus): string {
  const map: Record<OrderStatus, string> = {
    PENDING: 'dot-amber',
    PAID: 'dot-green',
    CANCELLED: 'dot-gray'
  }
  return map[status]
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

.filter-input {
  width: 200px;
}

.filter-input-sm {
  width: 170px;
}

.date-picker {
  width: 250px !important;
}

.filter-bar :deep(.el-input__wrapper) {
  background-color: var(--bg-surface) !important;
  border: 1px solid var(--border-hairline) !important;
}

.mono-text {
  font-family: var(--font-mono);
  font-size: 12.5px;
}

.muted-text {
  color: var(--ink-secondary);
}
</style>

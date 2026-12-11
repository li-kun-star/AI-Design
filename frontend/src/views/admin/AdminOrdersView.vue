<template>
  <div class="admin-orders-page">
    <el-card shadow="never" class="filter-card">
      <div class="filter-row">
        <el-input v-model="filters.orderNo" placeholder="订单号" clearable style="width: 200px" />
        <el-input v-model="filters.username" placeholder="用户账号" clearable style="width: 180px" />
        <el-select v-model="filters.status" placeholder="支付状态" clearable style="width: 150px">
          <el-option label="待支付" value="PENDING" />
          <el-option label="已支付" value="PAID" />
          <el-option label="已取消" value="CANCELLED" />
        </el-select>
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          style="width: 260px"
        />
        <el-button type="primary" @click="loadOrders">查询</el-button>
        <el-button @click="resetFilters">重置</el-button>
      </div>
    </el-card>

    <el-card shadow="never">
      <el-table v-loading="loading" :data="orders" stripe>
        <el-table-column prop="orderNo" label="订单号" min-width="200" />
        <el-table-column prop="username" label="用户账号" min-width="130" />
        <el-table-column prop="packageName" label="套餐" min-width="130" />
        <el-table-column label="金额" width="100">
          <template #default="{ row }">¥{{ (row.amountCents / 100).toFixed(2) }}</template>
        </el-table-column>
        <el-table-column prop="credits" label="点数" width="90" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" min-width="180">
          <template #default="{ row }">{{ new Date(row.createdAt).toLocaleString() }}</template>
        </el-table-column>
        <el-table-column label="支付时间" min-width="180">
          <template #default="{ row }">{{ row.paidAt ? new Date(row.paidAt).toLocaleString() : '—' }}</template>
        </el-table-column>
        <el-table-column prop="tradeNo" label="支付流水号" min-width="180">
          <template #default="{ row }">{{ row.tradeNo || '—' }}</template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && orders.length === 0" description="没有匹配的订单" />
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchAdminOrders } from '@/api/admin'
import { extractErrorMessage, isSessionExpiredError } from '@/api/client'
import type { OrderStatus, RechargeOrder } from '@/types/api'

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

function statusTagType(status: OrderStatus): 'warning' | 'success' | 'info' {
  const types: Record<OrderStatus, 'warning' | 'success' | 'info'> = {
    PENDING: 'warning',
    PAID: 'success',
    CANCELLED: 'info'
  }
  return types[status]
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

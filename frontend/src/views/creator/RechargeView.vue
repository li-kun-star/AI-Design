<template>
  <div class="recharge-page">
    <el-card shadow="never" class="balance-card">
      <div class="balance-row">
        <div>
          <span class="balance-label">当前剩余创意点数</span>
          <div class="balance-value">{{ auth.user?.credits ?? 0 }}</div>
        </div>
        <el-button @click="refreshAll">刷新额度与订单</el-button>
      </div>
    </el-card>

    <h3 class="section-title">选择充值套餐</h3>
    <el-row :gutter="16">
      <el-col v-for="pkg in packages" :key="pkg.id" :xs="24" :sm="8">
        <el-card shadow="hover" class="package-card">
          <h4>{{ pkg.name }}</h4>
          <div class="pkg-credits">{{ pkg.credits }} 点数</div>
          <div class="pkg-price">¥{{ (pkg.priceCents / 100).toFixed(2) }}</div>
          <el-button type="primary" :loading="submitting" style="width: 100%" @click="handleCreateOrder(pkg)">
            立即购买
          </el-button>
        </el-card>
      </el-col>
    </el-row>

    <h3 class="section-title">充值订单记录</h3>
    <el-card shadow="never">
      <el-table :data="orders" v-loading="loading" stripe>
        <el-table-column prop="orderNo" label="订单号" min-width="190" />
        <el-table-column prop="packageName" label="套餐" width="130" />
        <el-table-column label="金额" width="100">
          <template #default="{ row }">¥{{ (row.amountCents / 100).toFixed(2) }}</template>
        </el-table-column>
        <el-table-column prop="credits" label="点数" width="90" />
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="orderTagType(row.status)" size="small">{{ orderStatusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" min-width="170">
          <template #default="{ row }">{{ new Date(row.createdAt).toLocaleString() }}</template>
        </el-table-column>
        <el-table-column label="操作" width="190">
          <template #default="{ row }">
            <template v-if="row.status === 'PENDING'">
              <el-button size="small" type="primary" @click="openPayModal(row)">去支付</el-button>
              <el-button size="small" type="danger" plain @click="handleCancel(row.orderNo)">取消</el-button>
            </template>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="payModalOpen" title="支付收银台" width="420px">
      <div v-if="pendingOrder" class="checkout-box">
        <p><strong>订单号：</strong>{{ pendingOrder.orderNo }}</p>
        <p><strong>套餐：</strong>{{ pendingOrder.packageName }} ({{ pendingOrder.credits }} 点数)</p>
        <p><strong>应付金额：</strong>¥{{ (pendingOrder.amountCents / 100).toFixed(2) }}</p>
        <el-alert
          type="info"
          :closable="false"
          title="测试沙箱支付模式：点击下方按钮模拟第三方支付成功回调并实时入账"
          style="margin-top: 12px"
        />
      </div>
      <template #footer>
        <el-button @click="payModalOpen = false">稍后支付</el-button>
        <el-button type="success" :loading="paying" @click="handleSandboxPay">确认完成支付</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  cancelRechargeOrder,
  completeSandboxPayment,
  createRechargeOrder,
  fetchMyOrders,
  fetchRechargePackages
} from '@/api/recharge'
import { extractErrorMessage } from '@/api/client'
import { useCreatorAuthStore } from '@/stores/creatorAuth'
import type { OrderStatus, RechargeOrder, RechargePackage } from '@/types/api'

const auth = useCreatorAuthStore()

const packages = ref<RechargePackage[]>([])
const orders = ref<RechargeOrder[]>([])
const loading = ref(false)
const submitting = ref(false)

const payModalOpen = ref(false)
const pendingOrder = ref<RechargeOrder | null>(null)
const paying = ref(false)

onMounted(refreshAll)

async function refreshAll() {
  loading.value = true
  try {
    const [pkgs, orderList] = await Promise.all([
      fetchRechargePackages(),
      fetchMyOrders(),
      auth.fetchProfile()
    ])
    packages.value = pkgs
    orders.value = orderList
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '加载充值信息失败'))
  } finally {
    loading.value = false
  }
}

async function handleCreateOrder(pkg: RechargePackage) {
  submitting.value = true
  try {
    const res = await createRechargeOrder(pkg.id)
    orders.value.unshift(res.order)
    if (res.paymentUrl.startsWith('http')) {
      window.open(res.paymentUrl, '_blank')
    }
    pendingOrder.value = res.order
    payModalOpen.value = true
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '创建订单失败'))
  } finally {
    submitting.value = false
  }
}

function openPayModal(order: RechargeOrder) {
  pendingOrder.value = order
  payModalOpen.value = true
}

async function handleSandboxPay() {
  if (!pendingOrder.value) return
  paying.value = true
  try {
    await completeSandboxPayment(pendingOrder.value.orderNo)
    ElMessage.success('支付成功，点数已到账')
    payModalOpen.value = false
    await refreshAll()
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '支付处理失败'))
  } finally {
    paying.value = false
  }
}

async function handleCancel(orderNo: string) {
  try {
    await cancelRechargeOrder(orderNo)
    ElMessage.success('订单已取消')
    await refreshAll()
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '取消订单失败'))
  }
}

function orderStatusLabel(status: OrderStatus): string {
  const labels: Record<OrderStatus, string> = {
    PENDING: '待支付',
    PAID: '已支付',
    CANCELLED: '已取消'
  }
  return labels[status]
}

function orderTagType(status: OrderStatus): 'warning' | 'success' | 'info' {
  const types: Record<OrderStatus, 'warning' | 'success' | 'info'> = {
    PENDING: 'warning',
    PAID: 'success',
    CANCELLED: 'info'
  }
  return types[status]
}
</script>

<style scoped>
.balance-card {
  margin-bottom: 20px;
}
.balance-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.balance-label {
  font-size: 13px;
  color: #64748b;
}
.balance-value {
  font-size: 32px;
  font-weight: 700;
  color: #4f46e5;
  margin-top: 4px;
}
.section-title {
  margin: 20px 0 12px;
}
.package-card {
  text-align: center;
  margin-bottom: 16px;
}
.package-card h4 {
  margin: 0 0 8px;
}
.pkg-credits {
  font-size: 24px;
  font-weight: 700;
  color: #0f172a;
}
.pkg-price {
  font-size: 18px;
  color: #ea580c;
  margin: 8px 0 16px;
}
.muted {
  color: #94a3b8;
}
</style>

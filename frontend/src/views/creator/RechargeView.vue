<template>
  <div class="recharge-page">
    <div class="apple-page-header">
      <div>
        <h1 class="apple-page-title">额度与充值</h1>
        <p class="apple-page-desc">清晰透明的点数计费，无订阅捆绑，随时按需补充创意额度。</p>
      </div>
    </div>

    <!-- Apple Wallet Balance Hero -->
    <div class="wallet-hero">
      <div class="wallet-meta">
        <div class="balance-label">当前可用创意点数</div>
        <div class="balance-value tabular">
          {{ auth.user?.credits ?? 0 }}
          <span class="balance-unit">点数</span>
        </div>
        <div class="balance-note">风格迁移 2 点/次 · 文本生成 1 点/次 · 智能建议 1 点/次</div>
      </div>
      <button type="button" class="apple-btn apple-btn-secondary" @click="refreshAll">
        刷新额度与订单
      </button>
    </div>

    <h2 class="section-title">选择充值套餐</h2>
    <div class="pricing-grid">
      <div
        v-for="(pkg, idx) in packages"
        :key="pkg.id"
        class="tier-card"
        :class="{ featured: idx === 1 }"
      >
        <div class="tier-head">
          <span class="tier-name">{{ pkg.name }}</span>
          <span v-if="idx === 1" class="apple-pill apple-pill-blue">最受欢迎</span>
          <span v-else-if="idx === 0" class="apple-pill apple-pill-neutral">轻度尝鲜</span>
          <span v-else class="apple-pill apple-pill-neutral">工作室推荐</span>
        </div>

        <div class="pkg-price tabular">¥{{ (pkg.priceCents / 100).toFixed(2) }}</div>
        <div class="pkg-credits tabular">
          {{ pkg.credits }} 创意点数 · ¥{{ (pkg.priceCents / 100 / Math.max(pkg.credits, 1)).toFixed(2) }} / 点
        </div>

        <el-button
          :type="idx === 1 ? 'primary' : 'default'"
          size="large"
          :loading="submitting"
          class="buy-btn"
          :class="{ 'dark-buy-btn': idx === 2 }"
          @click="handleCreateOrder(pkg)"
        >
          立即购买
        </el-button>
      </div>
    </div>

    <div class="apple-card-table">
      <div class="table-head-bar">
        <h2 class="apple-card-title">充值订单记录</h2>
        <span class="table-hint">支持沙箱测试支付与实时入账</span>
      </div>

      <el-table :data="orders" v-loading="loading" stripe>
        <el-table-column prop="orderNo" label="订单号" min-width="200">
          <template #default="{ row }">
            <span class="mono-text tabular">{{ row.orderNo }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="packageName" label="套餐" width="130" />
        <el-table-column label="金额" width="105">
          <template #default="{ row }">
            <strong class="tabular">¥{{ (row.amountCents / 100).toFixed(2) }}</strong>
          </template>
        </el-table-column>
        <el-table-column prop="credits" label="点数" width="90">
          <template #default="{ row }">
            <span class="tabular">{{ row.credits }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="115">
          <template #default="{ row }">
            <span class="apple-pill" :class="orderPillClass(row.status)">
              <span class="status-dot" :class="orderDotClass(row.status)" />
              {{ orderStatusLabel(row.status) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" min-width="170">
          <template #default="{ row }">
            <span class="tabular muted-text">{{ new Date(row.createdAt).toLocaleString() }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="180" align="right">
          <template #default="{ row }">
            <template v-if="row.status === 'PENDING'">
              <button type="button" class="apple-btn apple-btn-xs apple-btn-primary" @click="openPayModal(row)">
                去支付
              </button>
              <button
                type="button"
                class="apple-btn apple-btn-xs apple-btn-ghost"
                style="margin-left: 6px"
                @click="handleCancel(row.orderNo)"
              >
                取消
              </button>
            </template>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="payModalOpen" title="支付收银台" width="420px">
      <div v-if="pendingOrder" class="checkout-box">
        <div class="checkout-summary">
          <div class="summary-row">
            <span>订单编号</span>
            <strong class="mono-text tabular">{{ pendingOrder.orderNo }}</strong>
          </div>
          <div class="summary-row">
            <span>所选套餐</span>
            <strong>{{ pendingOrder.packageName }}（{{ pendingOrder.credits }} 点数）</strong>
          </div>
          <div class="summary-row total-row">
            <span>应付金额</span>
            <strong class="total-amount tabular">¥{{ (pendingOrder.amountCents / 100).toFixed(2) }}</strong>
          </div>
        </div>
        <div class="sandbox-tip">
          测试沙箱支付模式：点击下方按钮模拟第三方支付成功回调并实时入账。
        </div>
      </div>
      <template #footer>
        <el-button @click="payModalOpen = false">稍后支付</el-button>
        <el-button type="primary" :loading="paying" @click="handleSandboxPay">确认完成支付</el-button>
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

function orderPillClass(status: OrderStatus): string {
  const map: Record<OrderStatus, string> = {
    PENDING: 'apple-pill-amber',
    PAID: 'apple-pill-green',
    CANCELLED: 'apple-pill-neutral'
  }
  return map[status]
}

function orderDotClass(status: OrderStatus): string {
  const map: Record<OrderStatus, string> = {
    PENDING: 'dot-amber',
    PAID: 'dot-green',
    CANCELLED: 'dot-gray'
  }
  return map[status]
}
</script>

<style scoped>
.wallet-hero {
  background: linear-gradient(135deg, #ffffff 0%, #f7f7fa 100%);
  border-radius: var(--radius-xl);
  box-shadow: var(--shadow-card);
  padding: 28px 32px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 20px;
  margin-bottom: 28px;
  position: relative;
  overflow: hidden;
}

.wallet-hero::after {
  content: '';
  position: absolute;
  right: -40px;
  top: -60px;
  width: 240px;
  height: 240px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(0, 113, 227, 0.07) 0%, transparent 70%);
  pointer-events: none;
}

.balance-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-secondary);
}

.balance-value {
  font-size: 44px;
  font-weight: 700;
  letter-spacing: -0.035em;
  line-height: 1.08;
  color: var(--ink-primary);
  margin-top: 6px;
}

.balance-unit {
  font-size: 18px;
  font-weight: 500;
  color: var(--ink-secondary);
  margin-left: 4px;
}

.balance-note {
  font-size: 12.5px;
  color: var(--ink-tertiary);
  margin-top: 8px;
}

.section-title {
  font-size: 18px;
  font-weight: 600;
  letter-spacing: -0.015em;
  margin: 0 0 14px;
  color: var(--ink-primary);
}

.pricing-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 18px;
  margin-bottom: 30px;
}

.tier-card {
  background: var(--bg-surface);
  border-radius: var(--radius-xl);
  box-shadow: var(--shadow-card);
  padding: 26px 24px;
  display: flex;
  flex-direction: column;
  transition: all 0.25s var(--ease-apple);
}

.tier-card:hover {
  transform: translateY(-3px);
  box-shadow: var(--shadow-card-hover);
}

.tier-card.featured {
  box-shadow: 0 8px 28px rgba(0, 113, 227, 0.11), inset 0 0 0 1.5px var(--accent);
}

.tier-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.tier-name {
  font-size: 16px;
  font-weight: 600;
  color: var(--ink-primary);
}

.pkg-price {
  font-size: 32px;
  font-weight: 700;
  letter-spacing: -0.03em;
  color: var(--ink-primary);
  margin: 16px 0 6px;
}

.pkg-credits {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--accent);
  margin-bottom: 22px;
}

.buy-btn {
  width: 100%;
  margin-top: auto;
}

.dark-buy-btn {
  background-color: var(--ink-primary) !important;
  border-color: var(--ink-primary) !important;
  color: #ffffff !important;
}

.dark-buy-btn:hover {
  background-color: #2c2c2e !important;
}

.table-head-bar {
  padding: 20px 24px 14px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.table-hint {
  font-size: 12px;
  color: var(--ink-tertiary);
}

.mono-text {
  font-family: var(--font-mono);
  font-size: 12.5px;
}

.muted-text {
  color: var(--ink-secondary);
}

.muted {
  color: var(--ink-quaternary);
}

.checkout-summary {
  background: var(--bg-surface-tertiary);
  border-radius: 14px;
  padding: 16px;
  border: 1px solid var(--border-hairline);
  display: flex;
  flex-direction: column;
  gap: 10px;
  font-size: 13.5px;
}

.summary-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.summary-row span {
  color: var(--ink-secondary);
}

.total-row {
  padding-top: 10px;
  border-top: 1px solid var(--border-hairline);
}

.total-amount {
  font-size: 18px;
  color: var(--ink-primary);
}

.sandbox-tip {
  margin-top: 14px;
  padding: 11px 14px;
  border-radius: 12px;
  background: var(--accent-soft);
  color: var(--accent);
  font-size: 12.5px;
  line-height: 1.5;
}

@media (max-width: 860px) {
  .pricing-grid {
    grid-template-columns: 1fr;
  }
}
</style>

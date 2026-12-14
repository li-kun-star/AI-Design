<template>
  <div class="admin-dashboard-page">
    <div class="apple-page-header">
      <div>
        <h1 class="apple-page-title">平台运行概览</h1>
        <p class="apple-page-desc">数据来源：ai_call_logs 事务记录与实时平台业务统计</p>
      </div>
      <div class="toolbar-actions">
        <div class="apple-segmented">
          <button
            v-for="opt in rangeOptions"
            :key="opt.value"
            type="button"
            :class="{ active: range === opt.value }"
            @click="selectRange(opt.value)"
          >
            {{ opt.label }}
          </button>
        </div>
        <button type="button" class="apple-btn apple-btn-sm apple-btn-outline" @click="loadMetrics">
          刷新
        </button>
      </div>
    </div>

    <div v-loading="loading" class="kpi-grid">
      <div class="kpi-card">
        <span class="kpi-label">周期活跃用户（去重）</span>
        <div class="kpi-value tabular">{{ metrics?.totalDau ?? 0 }}</div>
      </div>
      <div class="kpi-card">
        <span class="kpi-label">新增作品数</span>
        <div class="kpi-value tabular">{{ metrics?.newWorksCount ?? 0 }}</div>
      </div>
      <div class="kpi-card">
        <span class="kpi-label">AI 调用总量</span>
        <div class="kpi-value tabular">{{ metrics?.totalAiCalls ?? 0 }}</div>
      </div>
      <div class="kpi-card">
        <span class="kpi-label">AI 调用成功率</span>
        <div class="kpi-value success tabular">{{ formatPercent(metrics?.aiSuccessRate ?? 0) }}</div>
      </div>
      <div class="kpi-card">
        <span class="kpi-label">总消耗 Token</span>
        <div class="kpi-value tabular">{{ (metrics?.totalTokens ?? 0).toLocaleString() }}</div>
      </div>
    </div>

    <div class="apple-card chart-card">
      <div class="apple-card-header">
        <div>
          <h2 class="apple-card-title">日活与 AI 调用趋势</h2>
          <p class="apple-card-subtitle">鼠标悬停折线节点可查看各日期指标明细</p>
        </div>
      </div>
      <div ref="chartRef" class="trend-chart" />
    </div>

    <div class="apple-card-table">
      <div class="table-title-bar">
        <h2 class="apple-card-title">AI 能力调用分布与成功率</h2>
      </div>
      <el-table :data="metrics?.capabilityStats ?? []" stripe>
        <el-table-column label="能力类型" min-width="160">
          <template #default="{ row }">
            <strong>{{ capabilityLabel(row.capability) }}</strong>
          </template>
        </el-table-column>
        <el-table-column prop="totalCalls" label="调用总量" width="120">
          <template #default="{ row }">
            <span class="tabular">{{ row.totalCalls }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="successCalls" label="成功次数" width="120">
          <template #default="{ row }">
            <span class="tabular success-num">{{ row.successCalls }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="failedCalls" label="失败次数" width="110">
          <template #default="{ row }">
            <span class="tabular muted-num">{{ row.failedCalls }}</span>
          </template>
        </el-table-column>
        <el-table-column label="Token 消耗" width="130">
          <template #default="{ row }">
            <span class="tabular">{{ (row.totalTokens ?? 0).toLocaleString() }}</span>
          </template>
        </el-table-column>
        <el-table-column label="成功率" min-width="240">
          <template #default="{ row }">
            <div class="rate-cell">
              <div class="progress-track">
                <div class="progress-fill" :style="{ width: `${Math.min(100, Math.max(0, row.successRate))}%` }" />
              </div>
              <span class="tabular rate-num">{{ formatPercent(row.successRate) }}</span>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import * as echarts from 'echarts'
import { fetchDashboardMetrics, type DashboardRange } from '@/api/admin'
import { extractErrorMessage, isSessionExpiredError } from '@/api/client'
import type { AiCapability, DashboardMetrics } from '@/types/api'

const rangeOptions: Array<{ value: DashboardRange; label: string }> = [
  { value: 'today', label: '今日' },
  { value: '7d', label: '近 7 天' },
  { value: '30d', label: '近 30 天' }
]

const range = ref<DashboardRange>('today')
const metrics = ref<DashboardMetrics | null>(null)
const loading = ref(false)
const chartRef = ref<HTMLDivElement | null>(null)
let chart: echarts.ECharts | null = null

onMounted(loadMetrics)

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  chart?.dispose()
  chart = null
})

function selectRange(val: DashboardRange) {
  if (range.value === val) return
  range.value = val
  loadMetrics()
}

async function loadMetrics() {
  loading.value = true
  try {
    metrics.value = await fetchDashboardMetrics(range.value)
    await nextTick()
    renderChart()
  } catch (err) {
    if (!isSessionExpiredError(err)) {
      ElMessage.error(extractErrorMessage(err, '加载看板数据失败'))
    }
  } finally {
    loading.value = false
  }
}

function renderChart() {
  if (!chartRef.value) {
    return
  }
  if (!chart) {
    chart = echarts.init(chartRef.value)
    window.addEventListener('resize', handleResize)
  }

  const trend = metrics.value?.dailyTrend ?? []
  chart.setOption(
    {
      color: ['#34C759', '#0071E3', '#5856D6'],
      tooltip: {
        trigger: 'axis',
        backgroundColor: 'rgba(255, 255, 255, 0.94)',
        borderColor: 'rgba(0, 0, 0, 0.08)',
        borderWidth: 1,
        textStyle: { color: '#1D1D1F', fontSize: 12 }
      },
      legend: {
        data: ['日活用户', 'AI 调用量', 'AI 成功调用'],
        top: 0,
        right: 8,
        textStyle: { color: '#6E6E73', fontSize: 12 }
      },
      grid: { left: 46, right: 20, top: 44, bottom: 28 },
      xAxis: {
        type: 'category',
        boundaryGap: false,
        data: trend.map((point) => point.date),
        axisLine: { lineStyle: { color: 'rgba(0,0,0,0.08)' } },
        axisLabel: { color: '#86868B', fontSize: 11 }
      },
      yAxis: {
        type: 'value',
        minInterval: 1,
        splitLine: { lineStyle: { color: 'rgba(0,0,0,0.05)' } },
        axisLabel: { color: '#86868B', fontSize: 11 }
      },
      series: [
        {
          name: '日活用户',
          type: 'line',
          smooth: true,
          symbolSize: 6,
          lineStyle: { width: 2.5 },
          data: trend.map((point) => point.dau),
          areaStyle: {
            color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
              { offset: 0, color: 'rgba(52, 199, 89, 0.16)' },
              { offset: 1, color: 'rgba(52, 199, 89, 0)' }
            ])
          }
        },
        {
          name: 'AI 调用量',
          type: 'line',
          smooth: true,
          symbolSize: 6,
          lineStyle: { width: 2.5 },
          data: trend.map((point) => point.aiCalls),
          areaStyle: {
            color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
              { offset: 0, color: 'rgba(0, 113, 227, 0.14)' },
              { offset: 1, color: 'rgba(0, 113, 227, 0)' }
            ])
          }
        },
        {
          name: 'AI 成功调用',
          type: 'line',
          smooth: true,
          symbolSize: 5,
          lineStyle: { width: 2, type: 'dashed' },
          data: trend.map((point) => point.aiSuccessCalls)
        }
      ]
    },
    true
  )
}

function handleResize() {
  chart?.resize()
}

function formatPercent(value: number): string {
  return `${Number(value ?? 0).toFixed(2)}%`
}

function capabilityLabel(capability: AiCapability): string {
  const labels: Record<AiCapability, string> = {
    AGENT_CHAT: '智能体多轮对话',
    IMAGE_GENERATION: '智能体图像生成',
    COPYWRITING_DRAFT: '智能体文案定稿',
    STYLE_TRANSFER: '图像风格迁移（历史）',
    TEXT_CREATIVE: '文本创意生成（历史）',
    DESIGN_ADVICE: '智能设计辅助（历史）'
  }
  return labels[capability] ?? capability
}
</script>

<style scoped>
.toolbar-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 16px;
  margin-bottom: 20px;
}

.kpi-card {
  background: var(--bg-surface);
  border-radius: 18px;
  padding: 20px 22px;
  box-shadow: var(--shadow-card);
}

.kpi-label {
  font-size: 12.5px;
  color: var(--ink-secondary);
  font-weight: 500;
}

.kpi-value {
  margin-top: 8px;
  font-size: 30px;
  font-weight: 700;
  letter-spacing: -0.03em;
  color: var(--ink-primary);
}

.kpi-value.success {
  color: var(--ios-green);
}

.chart-card {
  margin-bottom: 20px;
}

.trend-chart {
  width: 100%;
  height: 300px;
}

.table-title-bar {
  padding: 20px 24px 12px;
}

.success-num {
  color: var(--ios-green);
  font-weight: 600;
}

.muted-num {
  color: var(--ink-secondary);
}

.rate-cell {
  display: flex;
  align-items: center;
  gap: 12px;
}

.progress-track {
  flex: 1;
  height: 6px;
  border-radius: 99px;
  background: var(--bg-surface-secondary);
  overflow: hidden;
}

.progress-fill {
  height: 100%;
  border-radius: 99px;
  background: var(--accent);
  transition: width 0.4s var(--ease-apple);
}

.rate-num {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-primary);
  min-width: 56px;
}

@media (max-width: 960px) {
  .kpi-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}

@media (max-width: 560px) {
  .kpi-grid {
    grid-template-columns: 1fr;
  }
}
</style>

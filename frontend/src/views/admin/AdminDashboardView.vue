<template>
  <div class="admin-dashboard-page">
    <div class="toolbar">
      <div>
        <h3>运营监控看板</h3>
        <p class="subtitle">数据来源：ai_call_logs 事务记录，与 Prometheus / Grafana 实时指标联动</p>
      </div>
      <div class="toolbar-actions">
        <el-radio-group v-model="range" @change="loadMetrics">
          <el-radio-button value="today">今日</el-radio-button>
          <el-radio-button value="7d">近 7 天</el-radio-button>
          <el-radio-button value="30d">近 30 天</el-radio-button>
        </el-radio-group>
        <el-button @click="loadMetrics">刷新</el-button>
        <a class="grafana-link" :href="grafanaUrl" target="_blank" rel="noopener">打开 Grafana 监控面板</a>
      </div>
    </div>

    <el-row v-loading="loading" :gutter="16" class="kpi-row">
      <el-col :xs="24" :sm="12" :md="6">
        <el-card shadow="never" class="kpi-card">
          <span class="kpi-label">周期活跃用户（去重）</span>
          <div class="kpi-value">{{ metrics?.totalDau ?? 0 }}</div>
        </el-card>
      </el-col>
      <el-col :xs="24" :sm="12" :md="6">
        <el-card shadow="never" class="kpi-card">
          <span class="kpi-label">新增作品数</span>
          <div class="kpi-value">{{ metrics?.newWorksCount ?? 0 }}</div>
        </el-card>
      </el-col>
      <el-col :xs="24" :sm="12" :md="6">
        <el-card shadow="never" class="kpi-card">
          <span class="kpi-label">AI 调用总量</span>
          <div class="kpi-value">{{ metrics?.totalAiCalls ?? 0 }}</div>
        </el-card>
      </el-col>
      <el-col :xs="24" :sm="12" :md="6">
        <el-card shadow="never" class="kpi-card">
          <span class="kpi-label">AI 调用成功率</span>
          <div class="kpi-value success">{{ formatPercent(metrics?.aiSuccessRate ?? 0) }}</div>
        </el-card>
      </el-col>
    </el-row>

    <el-card shadow="never" class="chart-card">
      <template #header>
        <span>日活与 AI 调用趋势</span>
      </template>
      <div ref="chartRef" class="trend-chart" />
    </el-card>

    <el-card shadow="never" class="capability-card">
      <template #header>
        <span>AI 能力调用分布与成功率</span>
      </template>
      <el-table :data="metrics?.capabilityStats ?? []" stripe>
        <el-table-column label="能力类型" min-width="160">
          <template #default="{ row }">{{ capabilityLabel(row.capability) }}</template>
        </el-table-column>
        <el-table-column prop="totalCalls" label="调用总量" width="120" />
        <el-table-column prop="successCalls" label="成功次数" width="120" />
        <el-table-column prop="failedCalls" label="失败次数" width="120" />
        <el-table-column label="成功率" min-width="220">
          <template #default="{ row }">
            <div class="rate-cell">
              <el-progress :percentage="row.successRate" :stroke-width="8" :show-text="false" />
              <span>{{ formatPercent(row.successRate) }}</span>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import * as echarts from 'echarts'
import { fetchDashboardMetrics, type DashboardRange } from '@/api/admin'
import { extractErrorMessage } from '@/api/client'
import type { AiCapability, DashboardMetrics } from '@/types/api'

const grafanaUrl = 'http://localhost:3000'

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

async function loadMetrics() {
  loading.value = true
  try {
    metrics.value = await fetchDashboardMetrics(range.value)
    await nextTick()
    renderChart()
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '加载看板数据失败'))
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
      tooltip: { trigger: 'axis' },
      legend: { data: ['日活用户', 'AI 调用量', 'AI 成功调用'], top: 0 },
      grid: { left: 48, right: 24, top: 44, bottom: 32 },
      xAxis: { type: 'category', boundaryGap: false, data: trend.map((point) => point.date) },
      yAxis: { type: 'value', minInterval: 1 },
      series: [
        {
          name: '日活用户',
          type: 'line',
          smooth: true,
          data: trend.map((point) => point.dau),
          areaStyle: { opacity: 0.15 }
        },
        {
          name: 'AI 调用量',
          type: 'line',
          smooth: true,
          data: trend.map((point) => point.aiCalls)
        },
        {
          name: 'AI 成功调用',
          type: 'line',
          smooth: true,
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
    STYLE_TRANSFER: '图像风格迁移',
    TEXT_CREATIVE: '文本创意生成',
    DESIGN_ADVICE: '智能设计辅助'
  }
  return labels[capability]
}
</script>

<style scoped>
.toolbar {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 16px;
}
.toolbar h3 {
  margin: 0;
}
.subtitle {
  margin: 6px 0 0;
  font-size: 12px;
  color: #64748b;
}
.toolbar-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}
.grafana-link {
  font-size: 13px;
  color: #4f46e5;
  text-decoration: none;
}
.grafana-link:hover {
  text-decoration: underline;
}
.kpi-row {
  margin-bottom: 16px;
}
.kpi-card {
  margin-bottom: 12px;
}
.kpi-label {
  font-size: 13px;
  color: #64748b;
}
.kpi-value {
  margin-top: 8px;
  font-size: 28px;
  font-weight: 700;
  color: #0f172a;
}
.kpi-value.success {
  color: #16a34a;
}
.chart-card {
  margin-bottom: 16px;
}
.trend-chart {
  width: 100%;
  height: 320px;
}
.rate-cell {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 13px;
  color: #334155;
}
.rate-cell :deep(.el-progress) {
  flex: 1;
}
</style>

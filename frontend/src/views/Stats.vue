<template>
  <div class="page" v-loading="loading">
    <div class="page-header">
      <div>
        <h2 class="page-title">学习报告</h2>
        <div class="page-sub">基于全部答题记录实时统计</div>
      </div>
      <el-button @click="refresh">刷新数据</el-button>
    </div>

    <div class="stat-grid">
      <div class="stat-card">
        <div class="stat-label">累计答题</div>
        <div class="stat-value">{{ report.overview?.totalAnswered || 0 }}<small>题</small></div>
      </div>
      <div class="stat-card">
        <div class="stat-label">总体正确率</div>
        <div class="stat-value">{{ report.overview?.correctRate || 0 }}<small>%</small></div>
      </div>
      <div class="stat-card">
        <div class="stat-label">已掌握知识点</div>
        <div class="stat-value">{{ report.overview?.masteredCount || 0 }}<small>个</small></div>
      </div>
      <div class="stat-card">
        <div class="stat-label">待巩固 / 薄弱</div>
        <div class="stat-value">{{ report.overview?.weakCount || 0 }}<small>薄弱</small></div>
      </div>
    </div>

    <div class="card">
      <h3 class="section-title">近 7 天答题量与正确率</h3>
      <div ref="trendRef" class="chart"></div>
    </div>

    <div class="card mt16">
      <h3 class="section-title">知识点掌握情况</h3>
      <div ref="masteryRef" class="chart"></div>
    </div>

    <div class="card mt16">
      <h3 class="section-title">薄弱知识点明细</h3>
      <el-table :data="weakRows" class="mt12">
        <el-table-column prop="name" label="知识点" min-width="200" />
        <el-table-column prop="total" label="答题数" width="100" />
        <el-table-column prop="correct" label="答对数" width="100" />
        <el-table-column label="正确率" width="120">
          <template #default="{ row }">{{ row.total ? Math.round((row.correct / row.total) * 100) : 0 }}%</template>
        </el-table-column>
        <el-table-column label="掌握度" width="220">
          <template #default="{ row }">
            <el-progress :percentage="Math.round(row.score)" :color="color(row.score)" :stroke-width="8" />
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 'MASTERED' ? 'success' : row.status === 'WEAK' ? 'danger' : 'warning'">
              {{ statusText(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import api from '../api'

const report = ref({})
const loading = ref(false)
const trendRef = ref(null)
const masteryRef = ref(null)
let trendChart = null
let masteryChart = null

const weakRows = computed(() => (report.value.mastery || []).slice(0, 12))

function color(score) {
  if (score < 60) return '#f56c6c'
  if (score < 80) return '#e6a23c'
  return '#67c23a'
}
function statusText(s) {
  return { WEAK: '薄弱', CONSOLIDATING: '待巩固', MASTERED: '已掌握' }[s] || '未学习'
}

function render() {
  const trend = report.value.trend || []
  if (trendRef.value) {
    trendChart = trendChart || echarts.init(trendRef.value)
    trendChart.setOption({
      grid: { left: 40, right: 40, top: 30, bottom: 30 },
      tooltip: { trigger: 'axis' },
      xAxis: { type: 'category', data: trend.map((t) => t.date) },
      yAxis: [{ type: 'value', name: '题量' }, { type: 'value', name: '正确率%', max: 100, splitLine: { show: false } }],
      series: [
        { name: '答题量', type: 'bar', barWidth: 20, itemStyle: { color: '#c7d3f8', borderRadius: [4, 4, 0, 0] }, data: trend.map((t) => t.answered) },
        { name: '正确率', type: 'line', yAxisIndex: 1, smooth: true, itemStyle: { color: '#4a6cf7' }, data: trend.map((t) => t.correctRate) }
      ]
    })
  }

  const rows = (report.value.mastery || []).slice(0, 10)
  if (masteryRef.value) {
    masteryChart = masteryChart || echarts.init(masteryRef.value)
    masteryChart.setOption({
      grid: { left: 130, right: 30, top: 20, bottom: 30 },
      tooltip: {},
      xAxis: { type: 'value', max: 100 },
      yAxis: { type: 'category', data: rows.map((r) => r.name) },
      series: [{
        type: 'bar',
        barWidth: 14,
        data: rows.map((r) => ({
          value: Math.round(r.score),
          itemStyle: { color: color(r.score), borderRadius: [0, 6, 6, 0] }
        }))
      }]
    })
  }
}

async function load() {
  loading.value = true
  try {
    report.value = await api.get('/learning/report')
    await nextTick()
    render()
  } finally {
    loading.value = false
  }
}

function refresh() {
  load()
}

function onResize() {
  trendChart?.resize()
  masteryChart?.resize()
}

onMounted(() => {
  load()
  window.addEventListener('resize', onResize)
})
onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  trendChart?.dispose()
  masteryChart?.dispose()
})
</script>

<style scoped>
.section-title {
  margin: 0 0 8px;
  font-size: 15px;
}
.chart {
  height: 280px;
}
</style>

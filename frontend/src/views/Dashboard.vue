<template>
  <div class="page">
    <div class="page-header">
      <div>
        <h2 class="page-title">{{ greeting }}，{{ store.user?.username }}</h2>
        <div class="page-sub">{{ today }} · 今天也要比昨天多会一个知识点</div>
      </div>
      <div class="flex-between" style="gap: 10px">
        <el-button :icon="Trophy" @click="$router.push('/exam')">模拟考试</el-button>
        <el-button type="primary" :icon="VideoPlay" @click="startSmart">开始智能练习</el-button>
      </div>
    </div>

    <div class="stat-grid">
      <div class="stat-card">
        <div class="stat-label">累计答题</div>
        <div class="stat-value">{{ overview.totalAnswered }}<small>题</small></div>
      </div>
      <div class="stat-card">
        <div class="stat-label">今日答题</div>
        <div class="stat-value">{{ overview.todayAnswered }}<small>题</small></div>
      </div>
      <div class="stat-card">
        <div class="stat-label">总体正确率</div>
        <div class="stat-value">{{ overview.correctRate }}<small>%</small></div>
      </div>
      <div class="stat-card">
        <div class="stat-label">连续学习</div>
        <div class="stat-value">{{ overview.streakDays }}<small>天</small></div>
      </div>
    </div>

    <div class="cols">
      <div class="card">
        <div class="flex-between">
          <h3 class="section-title">近 7 天学习趋势</h3>
          <span class="muted">答对率 / 答题量</span>
        </div>
        <div ref="trendRef" class="chart"></div>
      </div>

      <div class="card">
        <div class="flex-between">
          <h3 class="section-title">薄弱知识点</h3>
          <el-button link type="primary" @click="$router.push('/knowledge')">全部</el-button>
        </div>
        <div v-if="weakList.length === 0" class="muted mt16">还没有作答记录，先做几道题吧。</div>
        <div v-for="kp in weakList" :key="kp.knowledgeId" class="weak-item">
          <div class="flex-between">
            <span class="weak-name">{{ kp.name }}</span>
            <span class="muted">{{ kp.score }} 分</span>
          </div>
          <el-progress :percentage="Math.round(kp.score)" :stroke-width="8"
                       :color="progressColor(kp.score)" :show-text="false" />
        </div>
      </div>
    </div>

    <div class="card mt16">
      <div class="flex-between">
        <h3 class="section-title">今日推荐</h3>
        <span class="muted">点击任意一行即可直接开练</span>
      </div>
      <div v-if="recs.length === 0" class="muted mt12">暂无推荐，先完成一次练习。</div>
      <el-table v-else :data="recs" class="mt12" size="large" @row-click="startRec"
                :row-style="{ cursor: 'pointer' }">
        <el-table-column prop="content" label="题目" min-width="380" show-overflow-tooltip />
        <el-table-column label="类型" width="110">
          <template #default="{ row }">
            <el-tag :type="tagType(row.category)" effect="light" size="small">{{ tagText(row.category) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="reason" label="推荐理由" min-width="240" show-overflow-tooltip />
        <el-table-column label="操作" width="110">
          <template #default="{ row }">
            <el-button link type="primary" @click.stop="startRec(row)">开始练习</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import { VideoPlay, Trophy } from '@element-plus/icons-vue'
import * as echarts from 'echarts'
import api from '../api'
import { store } from '../store'

const router = useRouter()
const overview = ref({ totalAnswered: 0, todayAnswered: 0, correctRate: 0, streakDays: 0 })
const trend = ref([])
const mastery = ref([])
const recs = ref([])
const trendRef = ref(null)
let chart = null

const today = new Date().toLocaleDateString('zh-CN', { year: 'numeric', month: 'long', day: 'numeric', weekday: 'long' })
const greeting = computed(() => {
  const h = new Date().getHours()
  if (h < 6) return '夜深了'
  if (h < 11) return '早上好'
  if (h < 14) return '中午好'
  if (h < 19) return '下午好'
  return '晚上好'
})
const weakList = computed(() => mastery.value.slice(0, 5))

function progressColor(score) {
  if (score < 60) return '#f56c6c'
  if (score < 80) return '#e6a23c'
  return '#67c23a'
}
function tagType(c) {
  return { WEAK: 'danger', WRONG: 'warning', REVIEW: 'info', NEW: 'success' }[c] || 'info'
}
function tagText(c) {
  return { WEAK: '薄弱知识点', WRONG: '错题重练', REVIEW: '间隔复习', NEW: '新题检验' }[c] || '推荐'
}

function renderTrend() {
  if (!trendRef.value) return
  if (!chart) chart = echarts.init(trendRef.value)
  chart.setOption({
    grid: { left: 40, right: 40, top: 30, bottom: 30 },
    tooltip: { trigger: 'axis' },
    xAxis: { type: 'category', data: trend.value.map((t) => t.date), axisLine: { lineStyle: { color: '#dfe4ee' } } },
    yAxis: [
      { type: 'value', name: '题量', splitLine: { lineStyle: { color: '#f0f2f7' } } },
      { type: 'value', name: '正确率%', max: 100, splitLine: { show: false } }
    ],
    series: [
      {
        name: '答题量',
        type: 'bar',
        barWidth: 18,
        itemStyle: { color: '#c7d3f8', borderRadius: [4, 4, 0, 0] },
        data: trend.value.map((t) => t.answered)
      },
      {
        name: '正确率',
        type: 'line',
        yAxisIndex: 1,
        smooth: true,
        symbolSize: 7,
        itemStyle: { color: '#4a6cf7' },
        areaStyle: { color: 'rgba(74,108,247,0.08)' },
        data: trend.value.map((t) => t.correctRate)
      }
    ]
  })
}

function startSmart() {
  router.push({ path: '/practice', query: { mode: 'SMART', size: 10 } })
}

function startRec(row) {
  if (!row?.questionId) return
  router.push({ path: '/practice', query: { mode: 'SINGLE', questionId: row.questionId, size: 1 } })
}

async function load() {
  const [ov, tr, ma, rc] = await Promise.all([
    api.get('/learning/overview'),
    api.get('/learning/trend?days=7'),
    api.get('/learning/mastery'),
    api.get('/recommendations?size=6').catch(() => [])
  ])
  overview.value = ov
  trend.value = tr
  mastery.value = ma
  recs.value = rc || []
  await nextTick()
  renderTrend()
}

function onResize() {
  chart?.resize()
}

onMounted(() => {
  load()
  window.addEventListener('resize', onResize)
})
onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  chart?.dispose()
})
</script>

<style scoped>
.cols {
  display: grid;
  grid-template-columns: 1.4fr 1fr;
  gap: 14px;
}
.section-title {
  margin: 0 0 4px;
  font-size: 15px;
  font-weight: 600;
}
.chart {
  height: 260px;
  margin-top: 8px;
}
.weak-item {
  margin-top: 14px;
}
.weak-name {
  font-size: 14px;
}
</style>

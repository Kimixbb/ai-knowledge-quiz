<template>
  <div class="page exam-page" v-loading="loading">
    <!-- 考前须知 -->
    <div v-if="phase === 'intro'">
      <div class="page-header">
        <div>
          <h2 class="page-title">模拟考试</h2>
          <div class="page-sub">按科目一真实规则组卷：随机抽题、限时作答、交卷统一判分</div>
        </div>
        <el-button type="primary" size="large" :loading="starting" @click="startExam">开始考试</el-button>
      </div>

      <div class="rule-row">
        <div class="rule-card">
          <div class="rule-icon"><el-icon><Document /></el-icon></div>
          <div class="rule-value">{{ rules.count }}<small>题</small></div>
          <div class="rule-label">随机组卷，题库不足按实际题量</div>
        </div>
        <div class="rule-card">
          <div class="rule-icon"><el-icon><Timer /></el-icon></div>
          <div class="rule-value">{{ rules.minutes }}<small>分钟</small></div>
          <div class="rule-label">限时作答，时间到自动交卷</div>
        </div>
        <div class="rule-card">
          <div class="rule-icon"><el-icon><Medal /></el-icon></div>
          <div class="rule-value">90<small>分</small></div>
          <div class="rule-label">及格线，每题 1 分</div>
        </div>
        <div class="rule-card">
          <div class="rule-icon"><el-icon><Files /></el-icon></div>
          <div class="rule-value">交卷<small>判分</small></div>
          <div class="rule-label">作答中不显示对错，错题自动进错题本</div>
        </div>
      </div>

      <div class="card mt16">
        <div class="flex-between">
          <h3 class="section-title">历史成绩</h3>
          <span class="muted">点击任意一行查看详情</span>
        </div>
        <el-table v-if="records.length" :data="records" class="mt12" @row-click="openRecord"
                  :row-style="{ cursor: 'pointer' }">
          <el-table-column prop="score" label="分数" width="90">
            <template #default="{ row }">
              <b :class="row.passed ? 'pass' : 'fail'" style="font-size: 18px">{{ row.score }}</b>
            </template>
          </el-table-column>
          <el-table-column label="结果" width="100">
            <template #default="{ row }">
              <el-tag :type="row.passed ? 'success' : 'danger'" size="small" effect="light">
                {{ row.passed ? '及格' : '不及格' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="正确 / 总题" width="130">
            <template #default="{ row }">{{ row.correct }} / {{ row.total }}</template>
          </el-table-column>
          <el-table-column label="用时" width="100">
            <template #default="{ row }">{{ Math.ceil(row.durationSeconds / 60) }} 分钟</template>
          </el-table-column>
          <el-table-column label="交卷时间">
            <template #default="{ row }">{{ row.finishedAt }}</template>
          </el-table-column>
          <el-table-column label="操作" width="110">
            <template #default="{ row }">
              <el-button link type="primary" @click.stop="openRecord(row)">查看详情</el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-else description="还没有考试记录，先来一场模拟考" :image-size="80" />
      </div>
    </div>

    <!-- 考试中 -->
    <template v-else-if="phase === 'exam'">
      <div class="exam-bar">
        <div class="bar-left">
          <span class="exam-name">科目一模拟考试</span>
          <span class="muted">第 {{ index + 1 }} / {{ exam.total }} 题</span>
          <span class="muted">已答 {{ answeredCount }} 题</span>
        </div>
        <div class="bar-right">
          <span class="clock" :class="{ urgent: remaining <= 300 }">
            <el-icon><Timer /></el-icon>{{ formatTime(remaining) }}
          </span>
          <el-button type="danger" plain @click="confirmSubmit">交卷</el-button>
        </div>
      </div>

      <el-progress :percentage="((index + 1) / exam.total) * 100" :show-text="false" :stroke-width="4" />

      <div class="exam-body">
        <div class="question-panel">
          <div class="q-head">
            <el-tag size="small" effect="plain">单选题</el-tag>
            <el-tag size="small" effect="plain" type="info">难度 {{ current.difficulty }}</el-tag>
          </div>
          <h2 class="stem">{{ current.content }}</h2>
          <div v-for="opt in current.options" :key="opt.key" class="option-item"
               :class="{ active: answers[current.id] === opt.key }" @click="choose(opt.key)">
            <span class="option-key">{{ opt.key }}</span>
            <span class="option-text">{{ opt.content }}</span>
          </div>

          <div class="exam-actions">
            <el-button :disabled="index === 0" @click="prev">上一题</el-button>
            <el-button type="primary" @click="next">{{ index + 1 >= exam.total ? '检查答题卡' : '下一题' }}</el-button>
          </div>
        </div>

        <aside class="card card-panel">
          <div class="flex-between">
            <h4 class="side-title">答题卡</h4>
            <span class="muted">{{ answeredCount }}/{{ exam.total }}</span>
          </div>
          <div class="answer-sheet">
            <span v-for="(q, i) in exam.questions" :key="q.id" class="sheet-dot"
                  :class="{ done: !!answers[q.id], current: i === index }"
                  @click="index = i">{{ i + 1 }}</span>
          </div>
          <div class="legend muted">
            <span><i class="dot done"></i>已答</span>
            <span><i class="dot"></i>未答</span>
            <span><i class="dot current"></i>当前</span>
          </div>
          <el-button class="w100 mt12" type="danger" plain @click="confirmSubmit">交卷并查看成绩</el-button>
        </aside>
      </div>
    </template>

    <!-- 成绩 -->
    <template v-else>
      <div class="page-header">
        <div>
          <h2 class="page-title">考试结果</h2>
          <div class="page-sub">{{ result.passed ? '恭喜通过，继续保持' : '还差一点，重点补薄弱知识点' }}</div>
        </div>
        <div class="flex-between" style="gap: 8px">
          <el-button @click="phase = 'intro'; loadRecords()">返回</el-button>
          <el-button type="primary" @click="startExam">再考一次</el-button>
        </div>
      </div>

      <div class="result-grid">
        <div class="card score-card">
          <el-progress type="dashboard" :percentage="result.score" :width="180" :stroke-width="12"
                       :color="result.passed ? '#67c23a' : '#f56c6c'">
            <template #default>
              <div class="score-num" :class="result.passed ? 'pass' : 'fail'">{{ result.score }}</div>
              <div class="muted">分</div>
            </template>
          </el-progress>
          <el-tag :type="result.passed ? 'success' : 'danger'" effect="dark" size="large" class="mt12">
            {{ result.passed ? '及格' : '不及格' }}
          </el-tag>
          <p class="muted mt12">
            答对 {{ result.correct }} · 答错 {{ result.total - result.correct - unanswered }} · 未答 {{ unanswered }}
          </p>
          <p class="muted">共 {{ result.total }} 题，用时 {{ Math.ceil(result.durationSeconds / 60) }} 分钟</p>
        </div>

        <div class="card">
          <div class="flex-between">
            <h3 class="section-title">知识点得分</h3>
            <span class="muted">按正确率升序，优先补薄弱</span>
          </div>
          <div class="kp-scroll">
            <div v-for="kp in result.kpStats" :key="kp.knowledgeId" class="kp-row">
              <div class="flex-between">
                <span>{{ kp.name }}</span>
                <span class="muted">{{ kp.correct }}/{{ kp.total }}（{{ kp.accuracy }}%）</span>
              </div>
              <el-progress :percentage="kp.accuracy" :stroke-width="8" :show-text="false"
                           :color="kp.accuracy >= 90 ? '#67c23a' : kp.accuracy >= 60 ? '#e6a23c' : '#f56c6c'" />
            </div>
          </div>
        </div>
      </div>

      <div class="card mt16">
        <div class="flex-between">
          <h3 class="section-title">错题回顾（{{ result.wrongQuestionIds.length }}）</h3>
          <el-button link type="primary" @click="$router.push('/wrong')">去错题本练习</el-button>
        </div>
        <div class="muted mt12">本次答错和未作答的题目都已自动加入错题本。</div>
        <el-table :data="wrongQuestions" size="small" class="mt12" max-height="360">
          <el-table-column prop="content" label="题目" min-width="420" show-overflow-tooltip />
          <el-table-column label="操作" width="120">
            <template #default="{ row }">
              <el-button link type="primary" @click="review(row.id)">查看解析</el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-if="!result.wrongQuestionIds.length" description="全部答对，太强了" :image-size="80" />
      </div>
    </template>

    <el-dialog v-model="reviewVisible" title="题目解析" width="640px">
      <template v-if="reviewQuestion">
        <h3 class="stem">{{ reviewQuestion.content }}</h3>
        <div v-for="opt in reviewQuestion.options" :key="opt.key" class="option-item"
             :class="{ correct: opt.key === reviewQuestion.standardAnswer }">
          <span class="option-key">{{ opt.key }}</span>
          <span>{{ opt.content }}</span>
        </div>
        <el-alert class="mt12" type="success" :closable="false"
                  :title="`标准答案：${reviewQuestion.standardAnswer}`" />
        <div v-if="reviewQuestion.analysis" class="mt12">
          <p class="pre">{{ reviewQuestion.analysis.correctExplanation }}</p>
          <p v-if="reviewQuestion.analysis.memoryTips" class="muted">💡 {{ reviewQuestion.analysis.memoryTips }}</p>
        </div>
      </template>
    </el-dialog>

    <!-- 历史成绩详情 -->
    <el-dialog v-model="recordVisible" title="考试详情" width="760px">
      <div v-if="recordDetail" class="rec-detail">
        <div class="rec-head">
          <div class="rec-score" :class="recordDetail.passed ? 'pass' : 'fail'">
            {{ recordDetail.score }}<small>分</small>
          </div>
          <el-tag :type="recordDetail.passed ? 'success' : 'danger'" effect="light">
            {{ recordDetail.passed ? '及格' : '不及格' }}
          </el-tag>
          <span class="muted">
            答对 {{ recordDetail.correct }} / {{ recordDetail.total }} 题 ·
            用时 {{ Math.ceil(recordDetail.durationSeconds / 60) }} 分钟 ·
            {{ recordDetail.finishedAt }}
          </span>
        </div>

        <h4 class="sub-title">知识点得分</h4>
        <div class="kp-scroll" style="max-height: 200px">
          <div v-for="kp in recordDetail.kpStats" :key="kp.knowledgeId" class="kp-row">
            <div class="flex-between">
              <span>{{ kp.name }}</span>
              <span class="muted">{{ kp.correct }}/{{ kp.total }}（{{ kp.accuracy }}%）</span>
            </div>
            <el-progress :percentage="kp.accuracy" :stroke-width="6" :show-text="false"
                         :color="kp.accuracy >= 90 ? '#67c23a' : kp.accuracy >= 60 ? '#e6a23c' : '#f56c6c'" />
          </div>
        </div>

        <h4 class="sub-title">错题（{{ recordWrong.length }}）</h4>
        <el-table :data="recordWrong" size="small" max-height="260">
          <el-table-column prop="content" label="题目" min-width="380" show-overflow-tooltip />
          <el-table-column label="我的答案" width="100">
            <template #default="{ row }">{{ row.selected || '未答' }}</template>
          </el-table-column>
          <el-table-column prop="standardAnswer" label="正确答案" width="100" />
        </el-table>
      </div>
      <template #footer>
        <el-button @click="recordVisible = false">关闭</el-button>
        <el-button type="primary" @click="$router.push('/wrong'); recordVisible = false">
          去错题本练习
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Timer } from '@element-plus/icons-vue'
import api from '../api'

const rules = { count: 100, minutes: 45 }
const loading = ref(false)
const starting = ref(false)
const phase = ref('intro')
const exam = ref({ total: 0, minutes: 45, questions: [] })
const index = ref(0)
const answers = ref({})
const remaining = ref(0)
const elapsed = ref(0)
const result = ref({ score: 0, total: 0, correct: 0, passed: false, durationSeconds: 0, kpStats: [], wrongQuestionIds: [] })
const records = ref([])
const reviewVisible = ref(false)
const reviewQuestion = ref(null)
const recordVisible = ref(false)
const recordDetail = ref(null)
let timer = null

const current = computed(() => exam.value.questions[index.value] || {})
const answeredCount = computed(() => Object.keys(answers.value).length)
const unanswered = computed(() => Math.max(0, (result.value.total || 0) - answeredCount.value))
const wrongQuestions = computed(() =>
  result.value.wrongQuestionIds.map((id) => {
    const q = exam.value.questions.find((x) => x.id === id)
    return { id, content: q ? q.content : '题目 #' + id }
  })
)

const recordWrong = computed(() => (recordDetail.value?.answers || []).filter((a) => !a.correct))

function formatTime(sec) {
  const m = String(Math.floor(sec / 60)).padStart(2, '0')
  const s = String(sec % 60).padStart(2, '0')
  return `${m}:${s}`
}

function choose(key) {
  answers.value[current.value.id] = key
}

function prev() {
  if (index.value > 0) index.value--
}

function next() {
  if (index.value < exam.value.total - 1) index.value++
  else ElMessage.info('请检查答题卡，确认后交卷')
}

function tick() {
  remaining.value--
  elapsed.value++
  if (remaining.value <= 0) {
    clearInterval(timer)
    ElMessage.warning('考试时间到，自动交卷')
    doSubmit()
  }
}

async function startExam() {
  starting.value = true
  try {
    const data = await api.post('/exams', { count: rules.count, minutes: rules.minutes })
    exam.value = data
    answers.value = {}
    index.value = 0
    elapsed.value = 0
    remaining.value = data.minutes * 60
    phase.value = 'exam'
    clearInterval(timer)
    timer = setInterval(tick, 1000)
    window.scrollTo({ top: 0 })
  } finally {
    starting.value = false
  }
}

function confirmSubmit() {
  const unanswered = exam.value.total - answeredCount.value
  const tip = unanswered > 0
    ? `还有 ${unanswered} 题未作答，未答按错误计分，确定交卷？`
    : '确定交卷并查看成绩？'
  ElMessageBox.confirm(tip, '交卷确认', { type: 'warning', confirmButtonText: '交卷', cancelButtonText: '继续作答' })
    .then(doSubmit)
    .catch(() => {})
}

async function doSubmit() {
  clearInterval(timer)
  loading.value = true
  try {
    const payload = {
      answers: Object.entries(answers.value).map(([questionId, selectedAnswer]) => ({
        questionId: Number(questionId),
        selectedAnswer
      })),
      durationSeconds: elapsed.value
    }
    result.value = await api.post(`/exams/${exam.value.examId}/submit`, payload)
    phase.value = 'result'
    window.scrollTo({ top: 0 })
  } finally {
    loading.value = false
  }
}

async function review(id) {
  reviewQuestion.value = await api.get(`/questions/${id}`)
  reviewVisible.value = true
}

async function openRecord(row) {
  recordVisible.value = true
  recordDetail.value = null
  recordDetail.value = await api.get(`/exams/records/${row.id}`)
}

async function loadRecords() {
  records.value = await api.get('/exams/records', { params: { limit: 8 } })
}

onMounted(loadRecords)
onBeforeUnmount(() => clearInterval(timer))
</script>

<style scoped>
.exam-page {
  padding-bottom: 40px;
}
.intro-grid {
  display: grid;
  grid-template-columns: 380px 1fr;
  gap: 14px;
}
.rule-row {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
}
.rule-card {
  background: #fff;
  border-radius: 12px;
  padding: 20px;
  box-shadow: 0 2px 12px rgba(31, 45, 61, 0.06);
}
.rule-icon {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: #eef2ff;
  color: #4a6cf7;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  margin-bottom: 12px;
}
.rule-value {
  font-size: 26px;
  font-weight: 700;
  color: #2b3a55;
}
.rule-value small {
  font-size: 13px;
  font-weight: 400;
  color: #8492a6;
  margin-left: 4px;
}
.rule-label {
  font-size: 12px;
  color: #8492a6;
  margin-top: 6px;
  line-height: 1.5;
}
.rec-head {
  display: flex;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
}
.rec-score {
  font-size: 36px;
  font-weight: 800;
  line-height: 1;
}
.rec-score.pass {
  color: #529b2e;
}
.rec-score.fail {
  color: #c45656;
}
.rec-score small {
  font-size: 14px;
  font-weight: 400;
  margin-left: 2px;
}
.sub-title {
  margin: 18px 0 8px;
  font-size: 14px;
  color: #2b3a55;
}
.rule-list {
  margin: 12px 0 18px;
  padding-left: 20px;
  line-height: 2.1;
  color: #4b5a70;
  font-size: 14px;
}
.exam-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #fff;
  border-radius: 10px;
  padding: 12px 18px;
  margin-bottom: 10px;
  box-shadow: 0 2px 10px rgba(31, 45, 61, 0.05);
}
.bar-left,
.bar-right {
  display: flex;
  align-items: center;
  gap: 14px;
}
.exam-name {
  font-weight: 600;
}
.clock {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 18px;
  font-weight: 700;
  color: #2b3a55;
  font-variant-numeric: tabular-nums;
}
.clock.urgent {
  color: #f56c6c;
  animation: pulse 1s infinite;
}
@keyframes pulse {
  50% { opacity: 0.55; }
}
.exam-body {
  display: grid;
  grid-template-columns: 1fr 300px;
  gap: 14px;
  margin-top: 14px;
}
.question-panel {
  background: #fff;
  border-radius: 12px;
  padding: 24px 26px;
  box-shadow: 0 2px 12px rgba(31, 45, 61, 0.06);
}
.q-head {
  display: flex;
  gap: 8px;
  margin-bottom: 8px;
}
.stem {
  font-size: 18px;
  line-height: 1.8;
  margin: 6px 0 18px;
  font-weight: 600;
}
.option-text {
  line-height: 1.7;
}
.exam-actions {
  display: flex;
  justify-content: space-between;
  margin-top: 18px;
}
.card-panel {
  padding: 16px;
  align-self: start;
}
.side-title {
  margin: 0;
  font-size: 14px;
}
.answer-sheet {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 12px;
  max-height: 320px;
  overflow-y: auto;
}
.sheet-dot {
  width: 28px;
  height: 28px;
  border-radius: 6px;
  background: #f2f4f9;
  color: #8492a6;
  font-size: 12px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}
.sheet-dot.done {
  background: #dce6ff;
  color: #4a6cf7;
}
.sheet-dot.current {
  background: #4a6cf7;
  color: #fff;
}
.legend {
  display: flex;
  gap: 14px;
  margin-top: 10px;
  font-size: 12px;
}
.legend .dot {
  display: inline-block;
  width: 10px;
  height: 10px;
  border-radius: 3px;
  background: #f2f4f9;
  margin-right: 4px;
}
.legend .dot.done {
  background: #dce6ff;
}
.legend .dot.current {
  background: #4a6cf7;
}
.result-grid {
  display: grid;
  grid-template-columns: 340px 1fr;
  gap: 14px;
}
.score-card {
  text-align: center;
  padding: 28px;
}
.score-num {
  font-size: 48px;
  font-weight: 800;
  line-height: 1.2;
}
.score-num.pass {
  color: #529b2e;
}
.score-num.fail {
  color: #c45656;
}
.kp-row {
  margin-top: 14px;
}
.kp-scroll {
  max-height: 380px;
  overflow-y: auto;
  padding-right: 6px;
  margin-top: 6px;
}
.section-title {
  margin: 0;
  font-size: 15px;
}
.pre {
  white-space: pre-wrap;
  line-height: 1.9;
  color: #2b3a55;
}
.w100 {
  width: 100%;
}
</style>

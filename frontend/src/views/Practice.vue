<template>
  <div class="practice-page" v-loading="loading">
    <div v-if="error" class="empty-wrap">
      <el-empty :description="error">
        <el-button type="primary" @click="$router.push('/banks')">返回题库</el-button>
      </el-empty>
    </div>

    <template v-else-if="question">
      <div class="practice-header">
        <div class="left">
          <el-button link :icon="ArrowLeft" @click="exit">退出</el-button>
          <span class="mode-tag">{{ modeText }}</span>
          <span class="muted">第 {{ index + 1 }} / {{ total }} 题</span>
        </div>
        <div class="right">
          <span class="muted">用时 {{ formatTime(elapsed) }}</span>
          <el-button size="small" @click="finish">交卷</el-button>
        </div>
      </div>
      <el-progress :percentage="((index + 1) / total) * 100" :show-text="false" :stroke-width="4" />

      <div class="practice-body">
        <div class="question-panel">
          <div class="q-head">
            <el-tag size="small" effect="plain">{{ question.questionType === 'SINGLE_CHOICE' ? '单选题' : question.questionType }}</el-tag>
            <el-tag size="small" effect="plain" type="info">难度 {{ question.difficulty }}</el-tag>
          </div>
          <h2 class="stem">{{ question.content }}</h2>

          <div class="options">
            <div v-for="opt in question.options" :key="opt.key"
                 class="option-item"
                 :class="optionClass(opt)"
                 @click="choose(opt.key)">
              <span class="option-key">{{ opt.key }}</span>
              <span class="option-text">{{ opt.content }}</span>
              <el-icon v-if="submitted && opt.key === result?.standardAnswer" class="opt-icon ok"><CircleCheckFilled /></el-icon>
              <el-icon v-else-if="submitted && opt.key === selected && !result?.correct" class="opt-icon bad"><CircleCloseFilled /></el-icon>
            </div>
          </div>

          <div v-if="!submitted" class="submit-row">
            <el-button type="primary" size="large" :loading="submitting" :disabled="!selected" @click="submit">
              提交答案
            </el-button>
            <span class="muted">快捷键：A / B / C / D 选择，Enter 提交</span>
          </div>

          <transition name="fade">
            <div v-if="submitted" class="result-box" :class="result?.correct ? 'ok' : 'bad'">
              <div class="result-title">
                <el-icon><component :is="result?.correct ? 'CircleCheckFilled' : 'CircleCloseFilled'" /></el-icon>
                {{ result?.correct ? '回答正确' : '回答错误' }}
                <span class="muted">正确答案：{{ result?.standardAnswer }}</span>
              </div>
              <div v-if="result?.question?.analysis" class="analysis">
                <h4>解析</h4>
                <p class="pre">{{ result.question.analysis.correctExplanation }}</p>
                <div v-if="optionAnalysis.length" class="opt-analysis">
                  <div v-for="item in optionAnalysis" :key="item.key" class="oa-line">
                    <b>{{ item.key }}.</b> {{ item.text }}
                  </div>
                </div>
                <p v-if="result.question.analysis.memoryTips" class="tip">
                  💡 {{ result.question.analysis.memoryTips }}
                </p>
              </div>
              <div v-else class="analysis">
                <p class="muted">这道题还没有解析，可以生成 AI 解析，或直接问驾轻助手。</p>
                <el-button v-if="result?.question?.manageable" size="small" type="primary" :loading="generating"
                           @click="generateExplanation">
                  生成 AI 解析
                </el-button>
              </div>
              <div class="result-actions">
                <el-button @click="askAi">问问驾轻</el-button>
                <el-button @click="toggleFavorite">{{ question.favorite ? '取消收藏' : '收藏题目' }}</el-button>
                <el-button type="primary" @click="next">{{ index + 1 >= total ? '完成练习' : '下一题' }}</el-button>
              </div>
            </div>
          </transition>
        </div>

        <aside class="side-panel">
          <div class="card">
            <h4 class="side-title">关联知识点</h4>
            <div class="kp-list">
              <el-tag v-for="kp in question.knowledgePoints" :key="kp.id" effect="light" @click="goKp(kp)">
                {{ kp.name }}
              </el-tag>
              <span v-if="!question.knowledgePoints?.length" class="muted">暂无知识点</span>
            </div>
            <template v-if="result?.masteryScore !== null && result?.masteryScore !== undefined">
              <div class="mt16 muted">当前知识点掌握度</div>
              <el-progress :percentage="Math.round(result.masteryScore)" :color="masteryColor(result.masteryScore)" />
              <div class="muted" style="margin-top: 6px">状态：{{ statusText(result.masteryStatus) }}</div>
            </template>
          </div>
          <div class="card mt16">
            <h4 class="side-title">答题卡</h4>
            <div class="answer-sheet">
              <span v-for="i in total" :key="i" class="sheet-dot"
                    :class="{ done: i <= index, current: i === index + 1 }">{{ i }}</span>
            </div>
          </div>
          <div class="card mt16">
            <h4 class="side-title">驾轻助手</h4>
            <p class="muted">围绕当前题目追问，助手会结合题干、选项、答案和你的作答给出讲解。</p>
            <el-button class="w100" @click="askAi">开始追问</el-button>
          </div>
        </aside>
      </div>
    </template>

    <chat-drawer v-model="chatVisible" :question-id="question?.id" :question-title="question?.content"
                 :practice-session-id="sessionId" />

    <el-dialog v-model="summaryVisible" title="练习结果" width="460px">
      <div class="stat-grid" style="grid-template-columns: repeat(3, 1fr)">
        <div class="stat-card"><div class="stat-label">题量</div><div class="stat-value">{{ summary.total }}</div></div>
        <div class="stat-card"><div class="stat-label">答对</div><div class="stat-value">{{ summary.correct }}</div></div>
        <div class="stat-card"><div class="stat-label">正确率</div><div class="stat-value">{{ summary.accuracy }}<small>%</small></div></div>
      </div>
      <p class="muted">错题已自动加入错题本，相关知识点掌握度已更新。</p>
      <template #footer>
        <el-button @click="$router.push('/wrong')">查看错题本</el-button>
        <el-button type="primary" @click="again">再练一组</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft, CircleCheckFilled, CircleCloseFilled } from '@element-plus/icons-vue'
import api from '../api'
import ChatDrawer from '../components/ChatDrawer.vue'

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const error = ref('')
const sessionId = ref('')
const total = ref(0)
const index = ref(0)
const question = ref(null)
const selected = ref('')
const submitted = ref(false)
const submitting = ref(false)
const generating = ref(false)
const result = ref(null)
const elapsed = ref(0)
const summary = ref({})
const summaryVisible = ref(false)
const chatVisible = ref(false)
let timer = null

const mode = computed(() => route.query.mode || 'SEQUENTIAL')
const bankId = computed(() => Number(route.query.bankId) || null)
const knowledgeId = computed(() => Number(route.query.knowledgeId) || null)
const questionId = computed(() => Number(route.query.questionId) || null)
const size = computed(() => Number(route.query.size) || 10)
const modeText = computed(() => ({
  SEQUENTIAL: '顺序练习', RANDOM: '随机练习', KNOWLEDGE: '专项练习',
  WRONG: '错题练习', SMART: '智能练习', SINGLE: '单题练习'
}[mode.value] || '练习'))

const optionAnalysis = computed(() => {
  const map = result.value?.question?.analysis?.optionAnalysis
  if (!map) return []
  return Object.keys(map).map((key) => ({ key, text: map[key] }))
})

function choose(key) {
  if (submitted.value) return
  selected.value = key
}

function optionClass(opt) {
  if (!submitted.value) return { active: selected.value === opt.key }
  if (opt.key === result.value?.standardAnswer) return { correct: true }
  if (opt.key === selected.value && !result.value?.correct) return { wrong: true }
  return {}
}

function masteryColor(score) {
  if (score < 60) return '#f56c6c'
  if (score < 80) return '#e6a23c'
  return '#67c23a'
}
function statusText(s) {
  return { WEAK: '薄弱', CONSOLIDATING: '待巩固', MASTERED: '已掌握' }[s] || '—'
}

async function loadQuestion() {
  if (index.value === 0 && question.value == null) {
    const q = await api.get(`/practice/sessions/${sessionId.value}/next?index=0`)
    question.value = q
  } else {
    const q = await api.get(`/practice/sessions/${sessionId.value}/next?index=${index.value}`)
    if (!q) {
      finish()
      return
    }
    question.value = q
  }
  selected.value = ''
  submitted.value = false
  result.value = null
  elapsed.value = 0
}

async function submit() {
  if (!selected.value) {
    ElMessage.warning('请先选择答案')
    return
  }
  submitting.value = true
  try {
    result.value = await api.post('/practice/answers', {
      sessionId: sessionId.value,
      questionId: question.value.id,
      selectedAnswer: selected.value,
      durationSeconds: elapsed.value,
      mode: mode.value
    })
    submitted.value = true
  } finally {
    submitting.value = false
  }
}

async function generateExplanation() {
  if (!result.value?.question?.id || generating.value) return
  generating.value = true
  try {
    result.value.question = await api.post(`/questions/${result.value.question.id}/analyze`)
    ElMessage.success('AI 解析已生成')
  } finally {
    generating.value = false
  }
}

function next() {
  if (index.value + 1 >= total.value) {
    finish()
    return
  }
  index.value += 1
  loadQuestion()
}

async function finish() {
  if (!sessionId.value) {
    router.push('/banks')
    return
  }
  summary.value = await api.get(`/practice/sessions/${sessionId.value}/summary`)
  summaryVisible.value = true
}

function again() {
  summaryVisible.value = false
  const query = { ...route.query, t: Date.now() }
  delete query.sessionId
  router.replace({ path: '/practice', query })
  location.reload()
}

function exit() {
  router.push('/banks')
}

function askAi() {
  chatVisible.value = true
}

async function toggleFavorite() {
  const fav = !!question.value.favorite
  await api.post('/favorites', { questionId: question.value.id, favorite: !fav })
  question.value.favorite = !fav
  ElMessage.success(!fav ? '已收藏' : '已取消收藏')
}

function goKp(kp) {
  router.push({ path: '/knowledge', query: { kpId: kp.id } })
}

function formatTime(sec) {
  const m = String(Math.floor(sec / 60)).padStart(2, '0')
  const s = String(sec % 60).padStart(2, '0')
  return `${m}:${s}`
}

function onKey(e) {
  if (chatVisible.value || summaryVisible.value) return
  const key = e.key.toUpperCase()
  if (['A', 'B', 'C', 'D', 'E', 'F'].includes(key)) {
    if (!submitted.value) choose(key)
  } else if (e.key === 'Enter') {
    if (!submitted.value && selected.value) submit()
    else if (submitted.value) next()
  }
}

async function restoreSession(id) {
  const state = await api.get(`/practice/sessions/${id}`)
  sessionId.value = state.sessionId
  total.value = state.total
  index.value = Math.min(state.currentIndex, Math.max(state.total - 1, 0))
  const current = state.questions[index.value]
  if (!current) return
  question.value = current.question
  selected.value = current.selectedAnswer || ''
  submitted.value = current.answered
  elapsed.value = current.durationSeconds || 0
  result.value = current.answered ? {
    correct: current.correct,
    standardAnswer: current.standardAnswer,
    selectedAnswer: current.selectedAnswer,
    question: current.question
  } : null
}

onMounted(async () => {
  loading.value = true
  try {
    if (route.query.sessionId) {
      await restoreSession(String(route.query.sessionId))
    } else {
      const session = await api.post('/practice/sessions', {
        mode: mode.value,
        bankId: bankId.value,
        knowledgeId: knowledgeId.value,
        questionId: questionId.value,
        size: size.value
      })
      sessionId.value = session.sessionId
      total.value = session.total
      question.value = session.first
      await router.replace({ path: '/practice', query: { ...route.query, sessionId: session.sessionId } })
    }
    window.addEventListener('keydown', onKey)
    timer = setInterval(() => {
      if (!submitted.value) elapsed.value += 1
    }, 1000)
  } catch (e) {
    error.value = e.message || '开始练习失败'
  } finally {
    loading.value = false
  }
})

onBeforeUnmount(() => {
  clearInterval(timer)
  window.removeEventListener('keydown', onKey)
})
</script>

<style scoped>
.practice-page {
  padding: 18px 24px 30px;
  min-height: 100%;
}
.empty-wrap {
  display: flex;
  justify-content: center;
  padding-top: 80px;
}
.practice-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 8px;
}
.left,
.right {
  display: flex;
  align-items: center;
  gap: 12px;
}
.mode-tag {
  background: #eef2ff;
  color: #4a6cf7;
  border-radius: 6px;
  padding: 2px 10px;
  font-size: 13px;
}
.practice-body {
  display: grid;
  grid-template-columns: 1fr 320px;
  gap: 16px;
  margin-top: 16px;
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
  margin-bottom: 10px;
}
.stem {
  font-size: 18px;
  line-height: 1.8;
  margin: 8px 0 20px;
  font-weight: 600;
}
.option-text {
  line-height: 1.7;
}
.opt-icon {
  margin-left: auto;
  font-size: 18px;
}
.opt-icon.ok {
  color: #67c23a;
}
.opt-icon.bad {
  color: #f56c6c;
}
.submit-row {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-top: 18px;
}
.result-box {
  margin-top: 20px;
  border-radius: 10px;
  padding: 18px;
  border: 1px solid #e4e8f0;
}
.result-box.ok {
  background: #f8fdf4;
  border-color: #d9f0c5;
}
.result-box.bad {
  background: #fff8f8;
  border-color: #fbd7d7;
}
.result-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
  font-size: 16px;
}
.result-box.ok .result-title {
  color: #529b2e;
}
.result-box.bad .result-title {
  color: #c45656;
}
.analysis {
  margin-top: 12px;
}
.analysis h4 {
  margin: 6px 0;
}
.analysis .pre {
  white-space: pre-wrap;
  line-height: 1.9;
  color: #2b3a55;
}
.opt-analysis {
  background: #fff;
  border-radius: 8px;
  padding: 10px 14px;
  margin-top: 10px;
}
.oa-line {
  font-size: 13px;
  line-height: 1.9;
  color: #4b5a70;
}
.tip {
  margin-top: 10px;
  color: #8a6d3b;
  font-size: 13px;
}
.result-actions {
  display: flex;
  gap: 10px;
  margin-top: 16px;
}
.side-panel .card {
  padding: 16px;
}
.side-title {
  margin: 0 0 10px;
  font-size: 14px;
}
.kp-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.kp-list .el-tag {
  cursor: pointer;
}
.answer-sheet {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.sheet-dot {
  width: 26px;
  height: 26px;
  border-radius: 6px;
  background: #f2f4f9;
  color: #8492a6;
  font-size: 12px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.sheet-dot.done {
  background: #dce6ff;
  color: #4a6cf7;
}
.sheet-dot.current {
  background: #4a6cf7;
  color: #fff;
}
.w100 {
  width: 100%;
}
.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.2s;
}
.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}
</style>

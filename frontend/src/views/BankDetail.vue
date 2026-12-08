<template>
  <div class="page" v-loading="loading">
    <div class="page-header">
      <div>
        <el-button link :icon="ArrowLeft" @click="$router.push('/banks')">返回题库</el-button>
        <h2 class="page-title">{{ bank.name }}</h2>
        <div class="page-sub">{{ bank.subject }} · {{ bank.questionCount }} 道题 · {{ bank.visibility === 'PUBLIC' ? '公共题库' : '个人题库' }}</div>
      </div>
      <div class="flex-between" style="gap: 8px">
        <el-button @click="start('SEQUENTIAL')">顺序练习</el-button>
        <el-button @click="start('RANDOM')">随机练习</el-button>
        <el-upload v-if="canManage" :show-file-list="false" :http-request="doUpload" accept=".xlsx,.xls,.csv">
          <el-button type="primary" :icon="Upload">导入题目</el-button>
        </el-upload>
      </div>
    </div>

    <el-row :gutter="14">
      <el-col :span="16">
        <div class="card">
          <div class="flex-between">
            <h3 class="section-title">题目列表</h3>
            <el-pagination v-model:current-page="page" :page-size="size" :total="total"
                           layout="prev, pager, next" small @current-change="loadQuestions" />
          </div>
          <el-table :data="questions" class="mt12" @row-click="openQuestion"
                    :row-style="{ cursor: 'pointer' }">
            <el-table-column prop="id" label="#" width="60" />
            <el-table-column prop="content" label="题干" min-width="380" show-overflow-tooltip />
            <el-table-column label="知识点" width="170">
              <template #default="{ row }">
                <el-tag v-for="kp in row.knowledgePoints" :key="kp.id" size="small" effect="plain" class="kp-tag">
                  {{ kp.name }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="difficulty" label="难度" width="80" />
          </el-table>
        </div>
      </el-col>
      <el-col :span="8">
        <div class="card">
          <h3 class="section-title">知识点覆盖</h3>
          <div v-if="coverage.length === 0" class="muted mt12">暂无数据</div>
          <div v-for="c in coverage" :key="c.knowledgeId" class="cov-item">
            <span>{{ c.name }}</span>
            <el-tag size="small" effect="plain">{{ c.count }} 题</el-tag>
          </div>
        </div>
        <div class="card mt16">
          <h3 class="section-title">导入说明</h3>
          <ul class="tips">
            <li>支持 .xlsx / .xls / .csv</li>
            <li>表头包含：题干、A、B、C、D、答案（或「选项A」）</li>
            <li>判断题写「正确/错误」，答案填 A/B</li>
            <li>可选列：解析、难度、来源</li>
            <li>重复题会自动跳过，智能分析失败不影响题目入库</li>
          </ul>
        </div>
      </el-col>
    </el-row>

    <el-dialog v-model="resultVisible" title="导入结果" width="620px">
      <div class="stat-grid" style="grid-template-columns: repeat(4, 1fr)">
        <div class="stat-card"><div class="stat-label">总行数</div><div class="stat-value">{{ result.total }}</div></div>
        <div class="stat-card"><div class="stat-label">成功</div><div class="stat-value">{{ result.success }}</div></div>
        <div class="stat-card"><div class="stat-label">重复</div><div class="stat-value">{{ result.duplicate }}</div></div>
        <div class="stat-card"><div class="stat-label">失败</div><div class="stat-value">{{ result.fail }}</div></div>
      </div>
      <p class="muted">智能归类成功 {{ result.aiClassified }} 条，失败 {{ result.aiFailed }} 条（失败不影响题目入库）</p>
      <el-scrollbar v-if="result.errors?.length" max-height="200px">
        <div v-for="(e, i) in result.errors" :key="i" class="err-line">{{ e }}</div>
      </el-scrollbar>
      <template #footer>
        <el-button type="primary" @click="resultVisible = false">知道了</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft, Upload } from '@element-plus/icons-vue'
import api from '../api'
import { store } from '../store'

const route = useRoute()
const router = useRouter()
const bankId = Number(route.params.id)
const bank = ref({})
const questions = ref([])
const coverage = ref([])
const total = ref(0)
const page = ref(1)
const size = 10
const loading = ref(false)
const resultVisible = ref(false)
const result = ref({})

const canManage = computed(() => bank.value.ownerId === store.user?.id || store.user?.role === 'ADMIN')

async function loadBank() {
  bank.value = await api.get(`/banks/${bankId}`)
}

async function loadQuestions() {
  const res = await api.get(`/banks/${bankId}/questions`, { params: { page: page.value, size } })
  questions.value = res.records
  total.value = res.total
}

async function loadCoverage() {
  coverage.value = await api.get(`/banks/${bankId}/coverage`)
}

function openQuestion(row) {
  router.push(`/questions/${row.id}`)
}

function start(mode) {
  router.push({ path: '/practice', query: { mode, bankId, size: 10 } })
}

async function doUpload(option) {
  const fd = new FormData()
  fd.append('file', option.file)
  try {
    const res = await api.post(`/banks/${bankId}/import`, fd)
    result.value = res
    resultVisible.value = true
    ElMessage.success(`导入完成：成功 ${res.success} 题`)
    await Promise.all([loadBank(), loadQuestions(), loadCoverage()])
    option.onSuccess?.(res)
  } catch (e) {
    option.onError?.(e)
  }
}

onMounted(async () => {
  loading.value = true
  try {
    await loadBank()
    await Promise.all([loadQuestions(), loadCoverage()])
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.section-title {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
}
.kp-tag {
  margin-right: 4px;
  margin-bottom: 2px;
}
.cov-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 8px 0;
  border-bottom: 1px dashed #eef1f6;
  font-size: 13px;
}
.tips {
  margin: 8px 0 0;
  padding-left: 18px;
  color: #5b6b82;
  font-size: 13px;
  line-height: 1.9;
}
.analysis-text {
  line-height: 1.8;
  color: #2b3a55;
  white-space: pre-wrap;
}
.err-line {
  font-size: 13px;
  color: #f56c6c;
  line-height: 1.8;
}
</style>

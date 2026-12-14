<template>
  <div class="page" v-loading="loading">
    <div class="page-header">
      <div>
        <el-button link :icon="ArrowLeft" @click="goBack">返回</el-button>
        <h2 class="page-title">题目详情</h2>
        <div class="page-sub">{{ bankName }} · 难度 {{ question.difficulty }} · 题目 #{{ question.id }}</div>
      </div>
      <div class="flex-between" style="gap: 8px">
        <el-button v-if="question.manageable" @click="openKpEditor">编辑知识点</el-button>
        <el-button @click="toggleFavorite">{{ question.favorite ? '取消收藏' : '收藏题目' }}</el-button>
        <el-button type="primary" @click="chatVisible = true">问问驾轻</el-button>
      </div>
    </div>

    <div v-if="notFound" class="card">
      <el-empty description="题目不存在或已被删除">
        <el-button type="primary" @click="$router.push('/banks')">返回题库</el-button>
      </el-empty>
    </div>

    <div v-else class="detail-layout">
      <div class="card">
        <h3 class="stem">{{ question.content }}</h3>

        <div v-for="opt in question.options" :key="opt.key" class="option-item"
             :class="{ correct: opt.key === question.standardAnswer }">
          <span class="option-key">{{ opt.key }}</span>
          <span class="option-text">{{ opt.content }}</span>
          <el-icon v-if="opt.key === question.standardAnswer" class="ok"><CircleCheckFilled /></el-icon>
        </div>

        <el-alert class="mt12" type="success" :closable="false"
                  :title="`标准答案：${question.standardAnswer}`" />

        <div v-if="analysis" class="analysis mt16">
          <div class="flex-between">
            <h4>解析</h4>
            <el-button v-if="question.manageable" link size="small" :loading="generating" @click="generateExplanation">
              重新生成
            </el-button>
          </div>
          <p class="pre">{{ analysis.correctExplanation }}</p>
          <div v-if="optionAnalysis.length" class="opt-analysis">
            <div v-for="item in optionAnalysis" :key="item.key" class="oa-line">
              <b>{{ item.key }}.</b> {{ item.text }}
            </div>
          </div>
          <p v-if="analysis.memoryTips" class="tip">💡 {{ analysis.memoryTips }}</p>
        </div>
        <div v-else class="mt16">
          <el-empty description="这道题还没有解析" :image-size="80">
            <el-button v-if="question.manageable" size="small" type="primary" :loading="generating"
                       @click="generateExplanation">
              生成 AI 解析
            </el-button>
            <el-button size="small" @click="chatVisible = true">问问驾轻</el-button>
          </el-empty>
        </div>
      </div>

      <aside>
        <div class="card">
          <h4 class="side-title">关联知识点</h4>
          <div class="kp-list">
            <el-tag v-for="kp in question.knowledgePoints" :key="kp.id" effect="light"
                    class="kp-tag" @click="$router.push({ path: '/knowledge', query: { kpId: kp.id } })">
              {{ kp.name }}
            </el-tag>
            <span v-if="!question.knowledgePoints?.length" class="muted">暂未归类</span>
          </div>
          <el-button class="w100 mt16" type="primary" plain @click="practiceKp">专项练习该知识点</el-button>
        </div>

        <div class="card mt16">
          <h4 class="side-title">操作</h4>
          <el-button class="w100" @click="startBankPractice">进入题库练习</el-button>
          <el-button class="w100 mt12" @click="$router.push('/wrong')">去错题本</el-button>
        </div>
      </aside>
    </div>

    <chat-drawer v-model="chatVisible" :question-id="question.id" :question-title="question.content" />

    <el-dialog v-model="kpDialogVisible" title="编辑知识点" width="480px">
      <el-form label-width="90px">
        <el-form-item label="主知识点">
          <el-select v-model="kpForm.primaryKpId" filterable placeholder="选择主知识点" style="width: 100%">
            <el-option v-for="kp in kpOptions" :key="kp.id" :label="kp.name" :value="kp.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="次知识点">
          <el-select v-model="kpForm.secondaryKpIds" multiple filterable placeholder="可多选"
                     style="width: 100%">
            <el-option v-for="kp in secondaryKpOptions" :key="kp.id" :label="kp.name" :value="kp.id" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="kpDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingKp" @click="saveKnowledge">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft, CircleCheckFilled } from '@element-plus/icons-vue'
import api from '../api'
import ChatDrawer from '../components/ChatDrawer.vue'

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const generating = ref(false)
const notFound = ref(false)
const question = ref({ options: [], knowledgePoints: [] })
const bankName = ref('题库')
const chatVisible = ref(false)
const kpDialogVisible = ref(false)
const savingKp = ref(false)
const kpOptions = ref([])
const kpForm = reactive({ primaryKpId: null, secondaryKpIds: [] })

const analysis = computed(() => question.value.analysis || null)
const optionAnalysis = computed(() => {
  const map = analysis.value?.optionAnalysis
  if (!map) return []
  return Object.keys(map).map((key) => ({ key, text: map[key] }))
})
const secondaryKpOptions = computed(() => kpOptions.value.filter(kp => kp.id !== kpForm.primaryKpId))

function goBack() {
  if (window.history.length > 1) {
    router.back()
  } else {
    router.push('/banks')
  }
}

async function load() {
  const id = Number(route.params.id)
  if (!id) {
    notFound.value = true
    return
  }
  loading.value = true
  try {
    question.value = await api.get(`/questions/${id}`)
    if (question.value?.bankId) {
      try {
        const bank = await api.get(`/banks/${question.value.bankId}`)
        bankName.value = bank.name
      } catch (e) {
        bankName.value = '题库'
      }
    }
  } catch (e) {
    notFound.value = true
  } finally {
    loading.value = false
  }
}

async function generateExplanation() {
  if (!question.value?.id || generating.value) return
  generating.value = true
  try {
    question.value = await api.post(`/questions/${question.value.id}/analyze`)
    ElMessage.success('AI 解析已生成')
  } finally {
    generating.value = false
  }
}

function flattenKpTree(nodes, out = []) {
  for (const node of nodes || []) {
    out.push({ id: node.id, name: node.name })
    if (node.children?.length) flattenKpTree(node.children, out)
  }
  return out
}

async function openKpEditor() {
  if (!question.value.manageable) return
  try {
    if (kpOptions.value.length === 0) {
      kpOptions.value = flattenKpTree(await api.get('/knowledge/tree'))
    }
    const current = question.value.knowledgePoints || []
    kpForm.primaryKpId = current[0]?.id || null
    kpForm.secondaryKpIds = current.slice(1).map(kp => kp.id)
    kpDialogVisible.value = true
  } catch (e) {
    ElMessage.error('知识点加载失败，请稍后重试')
  }
}

async function saveKnowledge() {
  if (!kpForm.primaryKpId) {
    ElMessage.warning('请选择主知识点')
    return
  }
  savingKp.value = true
  try {
    await api.put(`/questions/${question.value.id}/knowledge`, {
      primaryKpId: kpForm.primaryKpId,
      secondaryKpIds: kpForm.secondaryKpIds
    })
    question.value = await api.get(`/questions/${question.value.id}`)
    kpDialogVisible.value = false
    ElMessage.success('知识点已更新')
  } finally {
    savingKp.value = false
  }
}

async function toggleFavorite() {
  const next = !question.value.favorite
  await api.post('/favorites', { questionId: question.value.id, favorite: next })
  question.value.favorite = next
  ElMessage.success(next ? '已收藏' : '已取消收藏')
}

function practiceKp() {
  const kp = question.value.knowledgePoints?.[0]
  if (!kp) {
    ElMessage.warning('该题还没有关联知识点')
    return
  }
  router.push({ path: '/practice', query: { mode: 'KNOWLEDGE', knowledgeId: kp.id, size: 10 } })
}

function startBankPractice() {
  router.push({ path: '/practice', query: { mode: 'SEQUENTIAL', bankId: question.value.bankId, size: 10 } })
}

onMounted(load)
</script>

<style scoped>
.detail-layout {
  display: grid;
  grid-template-columns: 1fr 300px;
  gap: 16px;
  align-items: start;
}
.stem {
  font-size: 18px;
  line-height: 1.8;
  margin: 0 0 18px;
}
.option-text {
  line-height: 1.7;
}
.option-item.correct {
  cursor: default;
}
.option-item .ok {
  margin-left: auto;
  color: #67c23a;
  font-size: 18px;
}
.analysis h4 {
  margin: 0 0 6px;
}
.pre {
  white-space: pre-wrap;
  line-height: 1.9;
  color: #2b3a55;
}
.opt-analysis {
  background: #f7f9ff;
  border-radius: 8px;
  padding: 10px 14px;
  margin-top: 8px;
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
.side-title {
  margin: 0 0 10px;
  font-size: 14px;
}
.kp-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.kp-tag {
  cursor: pointer;
}
.w100 {
  width: 100%;
}
</style>

<template>
  <div class="page">
    <div class="page-header">
      <div>
        <h2 class="page-title">知识点中心</h2>
        <div class="page-sub">知识树由智能归类 + 人工校正共同维护，颜色代表你的掌握程度</div>
      </div>
    </div>

    <div class="knowledge-layout">
      <div class="card tree-card">
        <el-input v-model="filterText" placeholder="搜索知识点" clearable size="small" class="mb12" />
        <el-tree ref="treeRef" :data="tree" node-key="id" :props="{ label: 'name', children: 'children' }"
                 :filter-node-method="filterNode" default-expand-all highlight-current
                 @node-click="onNodeClick">
          <template #default="{ data }">
            <span class="tree-node">
              <span class="dot" :style="{ background: dotColor(data.masteryScore) }"></span>
              <span class="node-name">{{ data.name }}</span>
              <span class="node-count">{{ data.questionCount }}</span>
            </span>
          </template>
        </el-tree>
      </div>

      <div class="detail-card">
        <div v-if="!detail" class="card empty">
          <el-empty description="选择左侧知识点查看详情" />
        </div>
        <template v-else>
          <div class="card">
            <div class="flex-between">
              <div>
                <h3 class="kp-title">{{ detail.name }}</h3>
                <p class="muted">{{ detail.description || '暂无描述' }}</p>
              </div>
              <el-button type="primary" @click="practiceKp">专项练习</el-button>
            </div>
            <div class="meta-row">
              <div class="meta"><span class="muted">题目数</span><b>{{ detail.questionCount }}</b></div>
              <div class="meta"><span class="muted">考纲权重</span><b>{{ detail.examWeight }}</b></div>
              <div class="meta"><span class="muted">掌握度</span><b>{{ mastery?.masteryScore ?? '—' }}</b></div>
              <div class="meta"><span class="muted">状态</span><b>{{ statusText(mastery?.masteryStatus) }}</b></div>
            </div>
            <el-progress v-if="mastery" :percentage="Math.round(mastery.masteryScore || 0)"
                         :color="dotColor(mastery.masteryScore)" :stroke-width="10" />
            <p class="muted mt12">
              已答 {{ mastery?.totalCount ?? 0 }} 题，答对 {{ mastery?.correctCount ?? 0 }} 题
            </p>
          </div>

          <div class="card mt16">
            <h4 class="section-title">关联题目</h4>
            <el-table :data="questions" size="small" class="mt12" @row-click="openQuestion"
                      :row-style="{ cursor: 'pointer' }">
              <el-table-column prop="content" label="题干" min-width="360" show-overflow-tooltip />
              <el-table-column prop="difficulty" label="难度" width="80" />
            </el-table>
            <div v-if="questions.length === 0" class="muted mt12">该知识点下暂无题目</div>
          </div>
        </template>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import api from '../api'

const route = useRoute()
const router = useRouter()
const tree = ref([])
const treeRef = ref(null)
const filterText = ref('')
const detail = ref(null)
const mastery = ref(null)
const questions = ref([])

watch(filterText, (v) => treeRef.value?.filter(v))

function filterNode(value, data) {
  if (!value) return true
  return (data.name || '').includes(value)
}

function dotColor(score) {
  if (score === null || score === undefined) return '#dcdfe6'
  if (score < 60) return '#f56c6c'
  if (score < 80) return '#e6a23c'
  return '#67c23a'
}

function statusText(s) {
  return { WEAK: '薄弱', CONSOLIDATING: '待巩固', MASTERED: '已掌握' }[s] || '未学习'
}

async function onNodeClick(data) {
  if (data.children?.length && !data.questionCount) {
    return
  }
  detail.value = data
  const [m, qs] = await Promise.all([
    api.get(`/knowledge/${data.id}/mastery`).catch(() => null),
    api.get(`/knowledge/${data.id}/questions`, { params: { page: 1, size: 10 } }).catch(() => ({ records: [] }))
  ])
  mastery.value = m
  questions.value = qs.records || []
}

function practiceKp() {
  router.push({ path: '/practice', query: { mode: 'KNOWLEDGE', knowledgeId: detail.value.id, size: 10 } })
}

function openQuestion(row) {
  router.push(`/questions/${row.id}`)
}

onMounted(async () => {
  tree.value = await api.get('/knowledge/tree')
  const targetId = Number(route.query.kpId)
  if (targetId) {
    const found = findNode(tree.value, targetId)
    if (found) {
      treeRef.value?.setCurrentKey(found.id)
      onNodeClick(found)
    }
  }
})

function findNode(nodes, id) {
  for (const n of nodes) {
    if (n.id === id) return n
    if (n.children) {
      const r = findNode(n.children, id)
      if (r) return r
    }
  }
  return null
}
</script>

<style scoped>
.knowledge-layout {
  display: grid;
  grid-template-columns: 300px 1fr;
  gap: 14px;
  align-items: start;
}
.tree-card {
  padding: 14px;
  max-height: calc(100vh - 160px);
  overflow-y: auto;
}
.mb12 {
  margin-bottom: 10px;
}
.tree-node {
  display: flex;
  align-items: center;
  gap: 6px;
  width: 100%;
}
.dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  display: inline-block;
}
.node-name {
  flex: 1;
  font-size: 13px;
}
.node-count {
  color: #a8b3c7;
  font-size: 12px;
}
.kp-title {
  margin: 0 0 4px;
  font-size: 18px;
}
.meta-row {
  display: flex;
  gap: 34px;
  margin: 16px 0 12px;
}
.meta {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.meta b {
  font-size: 18px;
}
.section-title {
  margin: 0;
  font-size: 15px;
}
.empty {
  padding: 60px 0;
}
</style>

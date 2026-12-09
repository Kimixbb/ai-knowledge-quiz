<template>
  <div class="page">
    <div class="page-header">
      <div>
        <h2 class="page-title">题库中心</h2>
        <div class="page-sub">公共题库所有人可用，个人题库仅自己可见</div>
      </div>
      <div class="flex-between" style="gap: 10px">
        <el-input v-model="keyword" placeholder="搜索题库名称" clearable style="width: 220px" @keyup.enter="load" />
        <el-button @click="load">搜索</el-button>
        <el-button type="primary" :icon="Plus" @click="openCreate">新建题库</el-button>
      </div>
    </div>

    <el-tabs v-model="tab" @tab-change="onTabChange">
      <el-tab-pane label="公共题库" name="public" />
      <el-tab-pane label="我的题库" name="mine" />
    </el-tabs>

    <div v-loading="loading" class="bank-grid">
      <div v-for="bank in filtered" :key="bank.id" class="bank-card">
        <div class="flex-between">
          <h3>{{ bank.name }}</h3>
          <el-tag :type="bank.visibility === 'PUBLIC' ? 'success' : 'info'" size="small" effect="plain">
            {{ bank.visibility === 'PUBLIC' ? '公共' : '私有' }}
          </el-tag>
        </div>
        <div class="muted">{{ bank.subject }}</div>
        <div class="grow mt12">
          <p class="desc">{{ bank.description || '暂无描述' }}</p>
          <div class="muted">{{ bank.questionCount }} 道题</div>
        </div>
        <div class="card-actions">
          <el-button type="primary" size="small" @click="startPractice(bank)">开始练习</el-button>
          <el-button size="small" @click="$router.push(`/banks/${bank.id}`)">查看详情</el-button>
        </div>
      </div>
      <el-empty v-if="!loading && filtered.length === 0" description="还没有题库，先创建一个吧" />
    </div>

    <el-dialog v-model="createVisible" title="新建题库" width="480px">
      <el-form :model="form" label-width="80px">
        <el-form-item label="题库名称">
          <el-input v-model="form.name" placeholder="例如：科目一 · 我的错题集" />
        </el-form-item>
        <el-form-item label="所属学科">
          <el-select v-model="form.subjectId" placeholder="选择学科" style="width: 100%">
            <el-option v-for="s in subjects" :key="s.id" :label="s.name" :value="s.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="可见范围">
          <el-radio-group v-model="form.visibility">
            <el-radio value="PRIVATE">仅自己可见</el-radio>
            <el-radio value="PUBLIC">公开（管理员可审核发布）</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="form.description" type="textarea" :rows="3" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="createBank">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import api from '../api'
import { store } from '../store'

const router = useRouter()
const loading = ref(false)
const creating = ref(false)
const banks = ref([])
const subjects = ref([])
const keyword = ref('')
const tab = ref('public')
const createVisible = ref(false)
const form = reactive({ name: '', subjectId: null, visibility: 'PRIVATE', description: '' })

const filtered = computed(() => {
  if (tab.value === 'mine') {
    return banks.value.filter((b) => b.ownerId === store.user?.id)
  }
  return banks.value.filter((b) => b.visibility === 'PUBLIC')
})

function onTabChange() {
  load()
}

async function load() {
  loading.value = true
  try {
    const res = await api.get('/banks', { params: { page: 1, size: 50, keyword: keyword.value || undefined } })
    banks.value = res.records || []
  } finally {
    loading.value = false
  }
}

async function openCreate() {
  if (subjects.value.length === 0) {
    subjects.value = await api.get('/subjects')
  }
  form.subjectId = subjects.value[0]?.id || null
  createVisible.value = true
}

async function createBank() {
  if (!form.name.trim()) {
    ElMessage.warning('请输入题库名称')
    return
  }
  creating.value = true
  try {
    await api.post('/banks', form)
    ElMessage.success('创建成功')
    createVisible.value = false
    form.name = ''
    form.description = ''
    await load()
  } finally {
    creating.value = false
  }
}

function startPractice(bank) {
  router.push({ path: '/practice', query: { mode: 'SEQUENTIAL', bankId: bank.id, size: 10 } })
}

onMounted(load)
</script>

<style scoped>
.desc {
  color: #5b6b82;
  font-size: 13px;
  line-height: 1.6;
  margin: 6px 0;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.card-actions {
  display: flex;
  gap: 8px;
  margin-top: 14px;
}
</style>

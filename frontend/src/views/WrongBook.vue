<template>
  <div class="page">
    <div class="page-header">
      <div>
        <h2 class="page-title">错题与收藏</h2>
        <div class="page-sub">答错的题会自动收录，连续答对 2 次后自动移出</div>
      </div>
      <el-button type="primary" @click="$router.push({ path: '/practice', query: { mode: 'WRONG', size: 10 } })">
        开始错题练习
      </el-button>
    </div>

    <el-tabs v-model="tab">
      <el-tab-pane :label="`错题本（${wrongs.length}）`" name="wrong">
        <div class="card">
          <el-table :data="wrongs" v-loading="loading" @row-click="practiceQuestion"
                    :row-style="{ cursor: 'pointer' }">
            <el-table-column prop="content" label="题干" min-width="420" show-overflow-tooltip />
            <el-table-column prop="wrongCount" label="答错次数" width="110" />
            <el-table-column label="最近答错" width="170">
              <template #default="{ row }">{{ row.lastWrongAt?.replace('T', ' ') }}</template>
            </el-table-column>
            <el-table-column label="操作" width="230">
              <template #default="{ row }">
                <el-button link type="primary" @click.stop="practiceQuestion(row)">重做</el-button>
                <el-button link @click.stop="openDetail(row)">详情</el-button>
                <el-button link type="primary" @click.stop="master(row)">已掌握</el-button>
                <el-button link type="danger" @click.stop="remove(row)">移除</el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-empty v-if="!loading && wrongs.length === 0" description="错题本是空的，继续保持！" />
        </div>
      </el-tab-pane>

      <el-tab-pane :label="`我的收藏（${favorites.length}）`" name="favorite">
        <div class="card">
          <el-table :data="favorites" @row-click="practiceQuestion" :row-style="{ cursor: 'pointer' }">
            <el-table-column prop="content" label="题干" min-width="420" show-overflow-tooltip />
            <el-table-column label="收藏时间" width="170">
              <template #default="{ row }">{{ row.createdAt?.replace('T', ' ') }}</template>
            </el-table-column>
            <el-table-column label="操作" width="170">
              <template #default="{ row }">
                <el-button link type="primary" @click.stop="practiceQuestion(row)">练习</el-button>
                <el-button link @click.stop="openDetail(row)">详情</el-button>
                <el-button link type="danger" @click.stop="unfavorite(row)">取消</el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-empty v-if="favorites.length === 0" description="还没有收藏题目" />
        </div>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import api from '../api'

const router = useRouter()
const tab = ref('wrong')
const wrongs = ref([])
const favorites = ref([])
const loading = ref(false)

function practiceQuestion(row) {
  router.push({ path: '/practice', query: { mode: 'SINGLE', questionId: row.questionId, size: 1 } })
}

function openDetail(row) {
  router.push(`/questions/${row.questionId}`)
}

async function loadWrongs() {
  loading.value = true
  try {
    wrongs.value = await api.get('/wrong-questions', { params: { page: 1, size: 100 } })
  } finally {
    loading.value = false
  }
}

async function loadFavorites() {
  favorites.value = await api.get('/favorites')
}

async function master(row) {
  await api.post(`/wrong-questions/${row.id}/master`)
  ElMessage.success('已标记为掌握')
  loadWrongs()
}

async function remove(row) {
  await api.delete(`/wrong-questions/${row.questionId}`)
  ElMessage.success('已移除')
  loadWrongs()
}

async function unfavorite(row) {
  await api.delete(`/favorites/${row.questionId}`)
  ElMessage.success('已取消收藏')
  loadFavorites()
}

onMounted(() => {
  loadWrongs()
  loadFavorites()
})
</script>

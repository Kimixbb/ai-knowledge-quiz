<template>
  <div class="page">
    <div class="page-header">
      <div>
        <h2 class="page-title">个人中心</h2>
        <div class="page-sub">学习数据、每日目标与账号设置</div>
      </div>
      <el-button @click="logout">退出登录</el-button>
    </div>

    <el-row :gutter="14">
      <!-- 左栏 -->
      <el-col :span="8">
        <div class="card profile-card">
          <div class="avatar-wrap" :class="{ uploading }" title="点击更换头像" @click="pickAvatar">
            <el-avatar :size="96" :src="avatarSrc" @error="avatarError = true">{{ initials }}</el-avatar>
            <div class="avatar-mask">
              <el-icon><Camera /></el-icon>
              <span>{{ uploading ? '上传中…' : '更换头像' }}</span>
            </div>
          </div>
          <input ref="fileInput" type="file" hidden
                 accept="image/png,image/jpeg,image/webp,image/gif" @change="onFileChange" />

          <h3>{{ store.user?.username }}</h3>
          <el-tag :type="isAdmin ? 'danger' : 'info'" effect="plain" size="small">
            {{ isAdmin ? '管理员' : '普通用户' }}
          </el-tag>
          <p class="muted mt12">用户 ID：{{ store.user?.id }}</p>
          <p class="muted">{{ store.user?.email || '未绑定邮箱' }}</p>
          <p class="muted">头像支持 PNG / JPG / WEBP / GIF，≤ 2MB</p>
        </div>

        <div class="card mt16">
          <div class="flex-between">
            <h3 class="section-title">今日目标</h3>
            <span class="muted">{{ plan.finishedCount || 0 }} / {{ plan.targetCount || 20 }} 题</span>
          </div>
          <el-progress class="mt12" :percentage="Math.min(100, plan.percent || 0)"
                       :status="plan.percent >= 100 ? 'success' : ''" :stroke-width="12" />
          <div class="goal-row mt12">
            <el-input-number v-model="targetInput" :min="1" :max="200" size="small" />
            <el-button size="small" type="primary" :loading="savingPlan" @click="savePlan">设为每日目标</el-button>
          </div>
          <p class="muted">目标按天独立计算，完成进度实时取自今日答题记录。</p>
        </div>

        <div class="card mt16">
          <h3 class="section-title">快捷入口</h3>
          <div class="quick-grid mt12">
            <div class="quick-item" @click="$router.push('/banks')">
              <el-icon class="qi-icon"><Collection /></el-icon>
              <div class="qi-body"><span>题库中心</span><b>{{ myBankCount }}</b></div>
            </div>
            <div class="quick-item" @click="$router.push('/wrong')">
              <el-icon class="qi-icon"><EditPen /></el-icon>
              <div class="qi-body"><span>错题本</span><b>{{ overview.wrongCount || 0 }}</b></div>
            </div>
            <div class="quick-item" @click="$router.push('/stats')">
              <el-icon class="qi-icon"><DataAnalysis /></el-icon>
              <div class="qi-body"><span>学习报告</span><b>{{ overview.correctRate || 0 }}%</b></div>
            </div>
            <div class="quick-item" @click="$router.push('/knowledge')">
              <el-icon class="qi-icon"><Share /></el-icon>
              <div class="qi-body"><span>知识点</span><b>{{ overview.masteredCount || 0 }}</b></div>
            </div>
          </div>
        </div>
      </el-col>

      <!-- 右栏 -->
      <el-col :span="16">
        <div class="stat-grid" style="grid-template-columns: repeat(4, 1fr)">
          <div class="stat-card">
            <div class="stat-label">累计答题</div>
            <div class="stat-value">{{ overview.totalAnswered || 0 }}<small>题</small></div>
          </div>
          <div class="stat-card">
            <div class="stat-label">正确率</div>
            <div class="stat-value">{{ overview.correctRate || 0 }}<small>%</small></div>
          </div>
          <div class="stat-card">
            <div class="stat-label">连续学习</div>
            <div class="stat-value">{{ overview.streakDays || 0 }}<small>天</small></div>
          </div>
          <div class="stat-card">
            <div class="stat-label">已掌握知识点</div>
            <div class="stat-value">{{ overview.masteredCount || 0 }}<small>个</small></div>
          </div>
        </div>

        <div class="card">
          <h3 class="section-title">基本信息</h3>
          <el-form :model="profileForm" label-width="100px" class="mt12">
            <el-form-item label="用户名">
              <el-input :model-value="store.user?.username" disabled />
            </el-form-item>
            <el-form-item label="邮箱">
              <el-input v-model="profileForm.email" placeholder="name@example.com" />
            </el-form-item>
            <el-form-item label="头像地址">
              <el-input v-model="profileForm.avatar" placeholder="点击左侧头像上传，或粘贴图片 URL" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="saving" @click="saveProfile">保存资料</el-button>
              <el-button v-if="store.user?.avatar" @click="clearAvatar">恢复默认头像</el-button>
            </el-form-item>
          </el-form>
        </div>

        <div class="card mt16">
          <div class="flex-between">
            <h3 class="section-title">最近答题</h3>
            <el-button link type="primary" @click="$router.push('/stats')">查看学习报告</el-button>
          </div>
          <el-table :data="recent" size="small" class="mt12" v-if="recent.length">
            <el-table-column prop="content" label="题目" min-width="320" show-overflow-tooltip />
            <el-table-column label="结果" width="80">
              <template #default="{ row }">
                <el-tag :type="row.correct ? 'success' : 'danger'" size="small" effect="light">
                  {{ row.correct ? '正确' : '错误' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="selectedAnswer" label="我的答案" width="90" />
            <el-table-column prop="standardAnswer" label="正确答案" width="90" />
            <el-table-column label="时间" width="170">
              <template #default="{ row }">{{ row.answeredAt?.replace('T', ' ') }}</template>
            </el-table-column>
          </el-table>
          <el-empty v-else description="还没有答题记录" :image-size="70" />
        </div>

        <div class="card mt16">
          <h3 class="section-title">修改密码</h3>
          <el-form :model="pwdForm" label-width="100px" class="mt12">
            <el-form-item label="原密码">
              <el-input v-model="pwdForm.oldPassword" type="password" show-password />
            </el-form-item>
            <el-form-item label="新密码">
              <el-input v-model="pwdForm.newPassword" type="password" show-password placeholder="至少 6 位" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="changing" @click="changePassword">修改密码</el-button>
            </el-form-item>
          </el-form>
        </div>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Camera, Collection, DataAnalysis, EditPen, Share } from '@element-plus/icons-vue'
import api from '../api'
import { store } from '../store'

const router = useRouter()
const saving = ref(false)
const changing = ref(false)
const uploading = ref(false)
const savingPlan = ref(false)
const avatarError = ref(false)
const fileInput = ref(null)

const overview = ref({})
const plan = ref({ targetCount: 20, finishedCount: 0, percent: 0 })
const targetInput = ref(20)
const myBankCount = ref(0)
const recent = ref([])

const profileForm = reactive({ email: '', avatar: '' })
const pwdForm = reactive({ oldPassword: '', newPassword: '' })

const isAdmin = computed(() => store.user?.role === 'ADMIN')
const initials = computed(() => (store.user?.username || 'U').slice(0, 1).toUpperCase())
const avatarSrc = computed(() => (!avatarError.value && store.user?.avatar) ? store.user.avatar : '')

watch(() => store.user?.avatar, () => {
  avatarError.value = false
})

function pickAvatar() {
  if (uploading.value) return
  fileInput.value?.click()
}

async function onFileChange(event) {
  const file = event.target.files?.[0]
  event.target.value = ''
  if (!file) return
  if (!file.type.startsWith('image/')) {
    ElMessage.warning('请选择图片文件')
    return
  }
  if (file.size > 2 * 1024 * 1024) {
    ElMessage.warning('图片不能超过 2MB，建议先压缩')
    return
  }
  uploading.value = true
  try {
    const fd = new FormData()
    fd.append('file', file)
    const res = await api.post('/files/avatar', fd)
    const user = await api.put('/users/me', { avatar: res.url })
    store.setUser(user)
    profileForm.avatar = res.url
    avatarError.value = false
    ElMessage.success('头像已更新')
  } finally {
    uploading.value = false
  }
}

async function clearAvatar() {
  const user = await api.put('/users/me', { avatar: '' })
  store.setUser(user)
  profileForm.avatar = ''
  ElMessage.success('已恢复默认头像')
}

async function saveProfile() {
  saving.value = true
  try {
    const user = await api.put('/users/me', profileForm)
    store.setUser(user)
    ElMessage.success('资料已更新')
  } finally {
    saving.value = false
  }
}

async function savePlan() {
  savingPlan.value = true
  try {
    plan.value = await api.put('/learning/plan', { targetCount: targetInput.value })
    ElMessage.success(`每日目标已设为 ${plan.value.targetCount} 题`)
  } finally {
    savingPlan.value = false
  }
}

async function changePassword() {
  if (!pwdForm.oldPassword || !pwdForm.newPassword) {
    ElMessage.warning('请填写原密码和新密码')
    return
  }
  if (pwdForm.newPassword.length < 6) {
    ElMessage.warning('新密码至少 6 位')
    return
  }
  changing.value = true
  try {
    await api.put('/users/password', pwdForm)
    pwdForm.oldPassword = ''
    pwdForm.newPassword = ''
    ElMessage.success('密码已修改')
  } finally {
    changing.value = false
  }
}

function logout() {
  store.logout()
  router.push('/login')
}

async function load() {
  const [ov, pl, banks, hist] = await Promise.all([
    api.get('/learning/overview').catch(() => ({})),
    api.get('/learning/plan').catch(() => ({ targetCount: 20, finishedCount: 0, percent: 0 })),
    api.get('/banks', { params: { page: 1, size: 50 } }).catch(() => ({ records: [] })),
    api.get('/practice/history', { params: { page: 1, size: 5 } }).catch(() => [])
  ])
  overview.value = ov || {}
  plan.value = pl || {}
  targetInput.value = plan.value.targetCount || 20
  myBankCount.value = (banks.records || []).filter((b) => b.ownerId === store.user?.id).length
  recent.value = hist || []
}

onMounted(() => {
  profileForm.email = store.user?.email || ''
  profileForm.avatar = store.user?.avatar || ''
  load()
})
</script>

<style scoped>
.profile-card {
  text-align: center;
  padding: 30px 20px;
}
.profile-card h3 {
  margin: 12px 0 6px;
}
.avatar-wrap {
  position: relative;
  width: 96px;
  height: 96px;
  margin: 0 auto 6px;
  border-radius: 50%;
  cursor: pointer;
  overflow: hidden;
}
.avatar-wrap :deep(.el-avatar) {
  font-size: 34px;
}
.avatar-mask {
  position: absolute;
  inset: 0;
  background: rgba(16, 26, 48, 0.55);
  color: #fff;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
  font-size: 12px;
  opacity: 0;
  transition: opacity 0.2s;
}
.avatar-wrap:hover .avatar-mask,
.avatar-wrap.uploading .avatar-mask {
  opacity: 1;
}
.section-title {
  margin: 0;
  font-size: 15px;
}
.goal-row {
  display: flex;
  align-items: center;
  gap: 8px;
}
.quick-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}
.quick-item {
  background: #f7f9ff;
  border-radius: 10px;
  padding: 12px;
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
  transition: background 0.15s;
}
.quick-item:hover {
  background: #eef2ff;
}
.qi-icon {
  font-size: 18px;
  color: #4a6cf7;
  background: #e6ecff;
  border-radius: 8px;
  padding: 8px;
}
.qi-body {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.qi-body span {
  font-size: 13px;
  color: #5b6b82;
}
.qi-body b {
  font-size: 18px;
  color: #2b3a55;
}
</style>

<template>
  <div class="login-page">
    <div class="login-card">
      <div class="brand">
        <div class="brand-mark">驾</div>
        <div>
          <div class="brand-title">驾轻 · 科目一刷题助手</div>
          <div class="brand-sub">驾轻就熟 · 逢考必过</div>
        </div>
      </div>

      <el-tabs v-model="tab" class="tabs">
        <el-tab-pane label="登录" name="login">
          <el-form :model="loginForm" label-position="top" @submit.prevent>
            <el-form-item label="用户名">
              <el-input v-model="loginForm.username" placeholder="请输入用户名" size="large" />
            </el-form-item>
            <el-form-item label="密码">
              <el-input v-model="loginForm.password" type="password" show-password size="large"
                        placeholder="请输入密码" @keyup.enter="doLogin" />
            </el-form-item>
            <el-button type="primary" size="large" class="submit" :loading="loading" @click="doLogin">
              登录
            </el-button>
            <div class="demo-tip">
              演示账号：<b>demo / demo123</b>　管理员：<b>admin / admin123</b>
            </div>
          </el-form>
        </el-tab-pane>

        <el-tab-pane label="注册" name="register">
          <el-form :model="regForm" label-position="top" @submit.prevent>
            <el-form-item label="用户名">
              <el-input v-model="regForm.username" placeholder="3-20 位字母或数字" size="large" />
            </el-form-item>
            <el-form-item label="邮箱（选填）">
              <el-input v-model="regForm.email" placeholder="用于找回账号" size="large" />
            </el-form-item>
            <el-form-item label="密码">
              <el-input v-model="regForm.password" type="password" show-password size="large"
                        placeholder="至少 6 位" @keyup.enter="doRegister" />
            </el-form-item>
            <el-button type="primary" size="large" class="submit" :loading="loading" @click="doRegister">
              注册并登录
            </el-button>
          </el-form>
        </el-tab-pane>
      </el-tabs>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import api from '../api'
import { store } from '../store'

const router = useRouter()
const tab = ref('login')
const loading = ref(false)
const loginForm = reactive({ username: 'demo', password: 'demo123' })
const regForm = reactive({ username: '', password: '', email: '' })

async function doLogin() {
  if (!loginForm.username || !loginForm.password) {
    ElMessage.warning('请输入用户名和密码')
    return
  }
  loading.value = true
  try {
    const data = await api.post('/auth/login', loginForm)
    store.setAuth(data.token, data.user)
    ElMessage.success('欢迎回来，' + data.user.username)
    router.push('/')
  } finally {
    loading.value = false
  }
}

async function doRegister() {
  if (!regForm.username || !regForm.password) {
    ElMessage.warning('请填写用户名和密码')
    return
  }
  if (regForm.password.length < 6) {
    ElMessage.warning('密码至少 6 位')
    return
  }
  loading.value = true
  try {
    const data = await api.post('/auth/register', regForm)
    store.setAuth(data.token, data.user)
    ElMessage.success('注册成功')
    router.push('/')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page {
  height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: radial-gradient(circle at 20% 20%, #2b3f7a 0%, #101a30 55%, #0a1120 100%);
}
.login-card {
  width: 420px;
  background: #fff;
  border-radius: 16px;
  padding: 30px 34px 26px;
  box-shadow: 0 20px 60px rgba(0, 0, 0, 0.35);
}
.brand {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 18px;
}
.brand-mark {
  width: 44px;
  height: 44px;
  border-radius: 12px;
  background: linear-gradient(135deg, #4a6cf7, #7c9cf5);
  color: #fff;
  font-size: 22px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
}
.brand-title {
  font-size: 17px;
  font-weight: 700;
}
.brand-sub {
  font-size: 12px;
  color: #8492a6;
  margin-top: 2px;
}
.tabs :deep(.el-tabs__nav-wrap::after) {
  display: none;
}
.submit {
  width: 100%;
  margin-top: 6px;
}
.demo-tip {
  margin-top: 14px;
  font-size: 12px;
  color: #8492a6;
  text-align: center;
}
</style>

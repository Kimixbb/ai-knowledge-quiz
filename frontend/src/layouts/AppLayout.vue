<template>
  <el-container class="layout">
    <el-aside width="212px" class="aside">
      <div class="logo">
        <div class="logo-mark">驾</div>
        <div>
          <div class="logo-title">驾轻</div>
          <div class="logo-sub">JIAQING · 驾考刷题</div>
        </div>
      </div>
      <el-menu :default-active="activePath" router class="menu">
        <el-menu-item index="/">
          <el-icon><House /></el-icon><span>学习概览</span>
        </el-menu-item>
        <el-menu-item index="/banks">
          <el-icon><Collection /></el-icon><span>题库中心</span>
        </el-menu-item>
        <el-menu-item index="/knowledge">
          <el-icon><Share /></el-icon><span>知识点中心</span>
        </el-menu-item>
        <el-menu-item index="/exam">
          <el-icon><Trophy /></el-icon><span>模拟考试</span>
        </el-menu-item>
        <el-menu-item index="/wrong">
          <el-icon><EditPen /></el-icon><span>错题与收藏</span>
        </el-menu-item>
        <el-menu-item index="/stats">
          <el-icon><DataAnalysis /></el-icon><span>学习报告</span>
        </el-menu-item>
        <el-menu-item index="/profile">
          <el-icon><User /></el-icon><span>个人中心</span>
        </el-menu-item>
      </el-menu>
      <div class="aside-footer">
        <div class="muted">v1.0 · 单机演示</div>
      </div>
    </el-aside>

    <el-container>
      <el-header class="header">
        <div class="header-title">{{ route.meta.title || '驾轻' }}</div>
        <div class="header-right">
          <el-tag v-if="isAdmin" type="danger" effect="plain" size="small">管理员</el-tag>
          <el-dropdown @command="onCommand">
            <span class="user-chip">
              <el-avatar :size="28" :src="headerAvatar" @error="headerAvatarError = true">{{ initials }}</el-avatar>
              <span class="username">{{ store.user?.username || '未登录' }}</span>
              <el-icon><ArrowDown /></el-icon>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="profile">个人中心</el-dropdown-item>
                <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>
      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { store } from '../store'

const route = useRoute()
const router = useRouter()
const headerAvatarError = ref(false)

const headerAvatar = computed(() => (!headerAvatarError.value && store.user?.avatar) ? store.user.avatar : '')
watch(() => store.user?.avatar, () => {
  headerAvatarError.value = false
})

const activePath = computed(() => {
  const p = route.path
  if (p.startsWith('/banks')) return '/banks'
  return p
})
const isAdmin = computed(() => store.user?.role === 'ADMIN')
const initials = computed(() => (store.user?.username || 'U').slice(0, 1).toUpperCase())

function onCommand(cmd) {
  if (cmd === 'logout') {
    store.logout()
    router.push('/login')
  } else if (cmd === 'profile') {
    router.push('/profile')
  }
}
</script>

<style scoped>
.layout {
  height: 100vh;
}
.aside {
  background: #1e2a44;
  display: flex;
  flex-direction: column;
  color: #fff;
}
.logo {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 20px 18px;
}
.logo-mark {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: linear-gradient(135deg, #4a6cf7, #7c9cf5);
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
  font-size: 18px;
}
.logo-title {
  font-size: 16px;
  font-weight: 600;
}
.logo-sub {
  font-size: 11px;
  color: #8fa3c8;
  letter-spacing: 1px;
}
.menu {
  border-right: none;
  background: transparent;
  flex: 1;
}
.menu :deep(.el-menu-item) {
  color: #b9c6dd;
  margin: 4px 10px;
  border-radius: 8px;
}
.menu :deep(.el-menu-item:hover) {
  background: rgba(255, 255, 255, 0.06);
  color: #fff;
}
.menu :deep(.el-menu-item.is-active) {
  background: #4a6cf7;
  color: #fff;
}
.aside-footer {
  padding: 14px 18px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
}
.aside-footer .muted {
  color: #6d7f9e;
}
.header {
  background: #fff;
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid #eef1f6;
}
.header-title {
  font-size: 16px;
  font-weight: 600;
}
.header-right {
  display: flex;
  align-items: center;
  gap: 12px;
}
.user-chip {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  outline: none;
}
.username {
  font-size: 14px;
}
.main {
  background: #f4f6fb;
  padding: 0;
  overflow-y: auto;
}
</style>

import { createRouter, createWebHashHistory } from 'vue-router'
import { store } from './store'
import AppLayout from './layouts/AppLayout.vue'

const routes = [
  { path: '/login', name: 'login', component: () => import('./views/Login.vue'), meta: { public: true } },
  {
    path: '/',
    component: AppLayout,
    children: [
      { path: '', name: 'dashboard', component: () => import('./views/Dashboard.vue'), meta: { title: '学习概览' } },
      { path: 'banks', name: 'banks', component: () => import('./views/Banks.vue'), meta: { title: '题库中心' } },
      { path: 'banks/:id', name: 'bankDetail', component: () => import('./views/BankDetail.vue'), meta: { title: '题库详情' } },
      { path: 'questions/:id', name: 'questionDetail', component: () => import('./views/QuestionDetail.vue'), meta: { title: '题目详情' } },
      { path: 'practice', name: 'practice', component: () => import('./views/Practice.vue'), meta: { title: '智能刷题' } },
      { path: 'exam', name: 'exam', component: () => import('./views/Exam.vue'), meta: { title: '模拟考试' } },
      { path: 'knowledge', name: 'knowledge', component: () => import('./views/Knowledge.vue'), meta: { title: '知识点中心' } },
      { path: 'wrong', name: 'wrong', component: () => import('./views/WrongBook.vue'), meta: { title: '错题与收藏' } },
      { path: 'stats', name: 'stats', component: () => import('./views/Stats.vue'), meta: { title: '学习报告' } },
      { path: 'profile', name: 'profile', component: () => import('./views/Profile.vue'), meta: { title: '个人中心' } }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/' }
]

const router = createRouter({
  history: createWebHashHistory(),
  routes
})

router.beforeEach((to) => {
  if (!to.meta.public && !store.token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.path === '/login' && store.token) {
    return { path: '/' }
  }
  return true
})

export default router

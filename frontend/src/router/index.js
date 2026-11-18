import { createRouter, createWebHistory } from 'vue-router'

const routes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('../views/auth/Login.vue'),
    meta: { requiresAuth: false }
  },
  {
    path: '/register',
    name: 'Register',
    component: () => import('../views/auth/Register.vue'),
    meta: { requiresAuth: false }
  },
  {
    path: '/',
    component: () => import('../layouts/MainLayout.vue'),
    meta: { requiresAuth: true },
    children: [
      {
        path: '',
        redirect: '/chat'
      },
      {
        path: 'chat',
        name: 'Chat',
        component: () => import('../views/chat/ChatView.vue'),
        meta: { title: '智能问答' }
      },
      {
        path: 'chat/history',
        name: 'ChatHistory',
        component: () => import('../views/chat/ChatHistory.vue'),
        meta: { title: '问答历史' }
      },
      {
        path: 'knowledge',
        name: 'Knowledge',
        component: () => import('../views/knowledge/KnowledgeView.vue'),
        meta: { title: '知识库管理', requiresAdmin: true }
      },
      {
        path: 'navigation',
        name: 'Navigation',
        component: () => import('../views/navigation/NavigationView.vue'),
        meta: { title: '办事导航' }
      },
      {
        path: 'memory',
        name: 'Memory',
        component: () => import('../views/memory/MemoryView.vue'),
        meta: { title: '我的记忆' }
      },
      {
        path: 'feedback',
        name: 'Feedback',
        component: () => import('../views/feedback/FeedbackView.vue'),
        meta: { title: '用户反馈' }
      },
      {
        path: 'statistics',
        name: 'Statistics',
        component: () => import('../views/statistics/StatisticsView.vue'),
        meta: { title: '数据统计', requiresAdmin: true }
      },
      {
        path: 'answer-feedback',
        name: 'AnswerFeedback',
        component: () => import('../views/feedback/AnswerFeedbackView.vue'),
        meta: { title: '评价看板', requiresAdmin: true }
      },
      {
        path: 'operation-logs',
        name: 'OperationLog',
        component: () => import('../views/system/OperationLogView.vue'),
        meta: { title: '操作日志', requiresAdmin: true }
      },
      {
        path: 'system',
        name: 'SystemStatus',
        component: () => import('../views/system/SystemStatusView.vue'),
        meta: { title: '系统状态', requiresAdmin: true }
      }
    ]
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

// 路由守卫
router.beforeEach((to, from, next) => {
  const token = localStorage.getItem('token')
  const role = localStorage.getItem('role')

  if (to.meta.requiresAuth !== false && !token) {
    next('/login')
  } else if (to.path === '/login' && token) {
    next('/')
  } else if (to.meta.requiresAdmin && role !== 'ADMIN') {
    // 非管理员访问管理页面，退回智能问答
    next('/chat')
  } else {
    next()
  }
})

export default router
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
        meta: { title: '知识库管理', requiresRole: ['ADMIN', 'REVIEWER', 'DEPT_ADMIN', 'TEACHER'] }
      },
      {
        path: 'pending',
        name: 'PendingAnswer',
        component: () => import('../views/departments/PendingAnswerView.vue'),
        meta: { title: '部门答疑', requiresRole: ['ADMIN', 'DEPT_ADMIN'] }
      },
      {
        path: 'departments',
        name: 'Departments',
        component: () => import('../views/departments/DepartmentView.vue'),
        meta: { title: '部门管理', requiresAdmin: true }
      },
      {
        path: 'users',
        name: 'Users',
        component: () => import('../views/system/UserManageView.vue'),
        meta: { title: '用户管理', requiresAdmin: true }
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
        meta: { title: '数据统计', requiresRole: ['ADMIN', 'AUDITOR'] }
      },
      {
        path: 'answer-feedback',
        name: 'AnswerFeedback',
        component: () => import('../views/feedback/AnswerFeedbackView.vue'),
        meta: { title: '评价看板', requiresRole: ['ADMIN', 'AUDITOR'] }
      },
      {
        path: 'operation-logs',
        name: 'OperationLog',
        component: () => import('../views/system/OperationLogView.vue'),
        meta: { title: '操作日志', requiresRole: ['ADMIN', 'AUDITOR'] }
      },
      {
        path: 'system',
        name: 'SystemStatus',
        component: () => import('../views/system/SystemStatusView.vue'),
        meta: { title: '系统状态', requiresRole: ['ADMIN', 'AUDITOR'] }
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
    // 仅超级管理员的页面（统计/日志/部门管理）
    next('/chat')
  } else if (to.meta.requiresRole && !to.meta.requiresRole.includes(role)) {
    // 角色白名单页面（知识库/部门答疑：ADMIN 或 DEPT_ADMIN）
    next('/chat')
  } else {
    next()
  }
})

export default router
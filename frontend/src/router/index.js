import { createRouter, createWebHistory } from 'vue-router'
import { loadAdminComponents } from '../global-components'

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
        meta: { title: '知识库管理', requiresPerm: 'knowledge:view' }
      },
      {
        path: 'pending',
        name: 'PendingAnswer',
        component: () => import('../views/departments/PendingAnswerView.vue'),
        meta: { title: '部门答疑', requiresPerm: 'pending:answer' }
      },
      {
        path: 'departments',
        name: 'Departments',
        component: () => import('../views/departments/DepartmentView.vue'),
        meta: { title: '部门管理', requiresPerm: 'dept:manage' }
      },
      {
        path: 'users',
        name: 'Users',
        component: () => import('../views/system/UserManageView.vue'),
        meta: { title: '用户管理', requiresPerm: 'user:manage' }
      },
      {
        path: 'permissions',
        name: 'Permissions',
        component: () => import('../views/system/PermissionView.vue'),
        meta: { title: '权限配置', requiresPerm: 'permission:manage' }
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
        meta: { title: '数据统计', requiresPerm: 'stats:view' }
      },
      {
        path: 'answer-feedback',
        name: 'AnswerFeedback',
        component: () => import('../views/feedback/AnswerFeedbackView.vue'),
        meta: { title: '评价看板', requiresPerm: 'feedback:view' }
      },
      {
        path: 'operation-logs',
        name: 'OperationLog',
        component: () => import('../views/system/OperationLogView.vue'),
        meta: { title: '操作日志', requiresPerm: 'log:view' }
      },
      {
        path: 'system',
        name: 'SystemStatus',
        component: () => import('../views/system/SystemStatusView.vue'),
        meta: { title: '系统状态', requiresPerm: 'system:view' }
      },
      {
        path: 'integration',
        name: 'DbIntegration',
        component: () => import('../views/system/IntegrationView.vue'),
        meta: { title: '数据库接入', requiresPerm: 'integration:manage' }
      }
    ]
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

// 首屏三个页面只用 element-core.js 里的组件；其余页面才需要 element-admin.js
const FIRST_SCREEN = new Set(['Login', 'Register', 'Chat'])

// 路由守卫
router.beforeEach(async (to, from, next) => {
  const token = localStorage.getItem('token')
  const role = localStorage.getItem('role')
  let perms = []
  try {
    perms = JSON.parse(localStorage.getItem('permissions') || '[]')
  } catch (e) {
    perms = []
  }

  if (to.meta.requiresAuth !== false && !token) {
    next('/login')
  } else if (to.path === '/login' && token) {
    next('/')
  } else if (to.meta.requiresPerm && !perms.includes(to.meta.requiresPerm)) {
    // 按权限点拦页面：菜单藏起来只是体验，直接敲 URL 也进不去
    next('/chat')
  } else if (to.meta.requiresAdmin && role !== 'ADMIN') {
    // 兼容旧标记（当前路由已全部改为 requiresPerm）
    next('/chat')
  } else if (to.meta.requiresRole && !to.meta.requiresRole.includes(role)) {
    next('/chat')
  } else {
    // 管理页组件（表格 / 上传 / 日期选择器…）单独一个 chunk，首次进入时才下载。
    // await 保证它们在该页面渲染前就注册好，否则模板会报 Failed to resolve component。
    if (!FIRST_SCREEN.has(to.name)) {
      await loadAdminComponents()
    }
    next()
  }
})

export default router
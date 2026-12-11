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
        meta: { title: '问答历史', requiresPerm: 'chat:history' }
      },
      {
        path: 'knowledge',
        name: 'Knowledge',
        component: () => import('../views/knowledge/KnowledgeView.vue'),
        // 能看（view）、能传（upload）、能审（review）、能删（delete）、能做运维，
        // 任一条都得进得来——只给「上传资料」的人也要有页面可用
        meta: {
          title: '知识库管理',
          requiresPerm: [
            'knowledge:view', 'knowledge:upload', 'knowledge:review', 'knowledge:delete',
            'knowledge:reindex', 'knowledge:summary', 'knowledge:cache', 'knowledge:trace'
          ]
        }
      },
      {
        path: 'graph',
        name: 'KnowledgeGraph',
        component: () => import('../views/knowledge/GraphView.vue'),
        // 图谱看板归知识库：能看知识库或能重建索引都能进
        meta: { title: '知识图谱', requiresPerm: ['knowledge:view', 'knowledge:reindex'] }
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
        // 能看成员名单（dept:view）、能改成员（dept:member）、能改部门本身（dept:manage）都能进
        meta: { title: '部门管理', requiresPerm: ['dept:view', 'dept:member', 'dept:manage'] }
      },
      {
        path: 'users',
        name: 'Users',
        component: () => import('../views/system/UserManageView.vue'),
        meta: {
          title: '用户管理',
          requiresPerm: ['user:view', 'user:manage', 'user:reset-password']
        }
      },
      {
        path: 'permissions',
        name: 'Permissions',
        component: () => import('../views/system/PermissionView.vue'),
        // 三个标签页各有各的权限点，有任意一个就能进（页内再按点隐藏无权的标签）
        meta: {
          title: '权限配置',
          requiresPerm: ['permission:manage', 'permission:assign', 'role:manage']
        }
      },
      {
        path: 'navigation',
        name: 'Navigation',
        component: () => import('../views/navigation/NavigationView.vue'),
        // 看导航（nav:view）与维护导航（nav:manage）都能进，页内再按点显示新增/删除
        meta: { title: '办事导航', requiresPerm: ['nav:view', 'nav:manage'] }
      },
      {
        path: 'memory',
        name: 'Memory',
        component: () => import('../views/memory/MemoryView.vue'),
        meta: { title: '我的记忆', requiresPerm: 'memory:view' }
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
  } else if (
    to.meta.requiresPerm &&
    ![].concat(to.meta.requiresPerm).some((p) => perms.includes(p))
  ) {
    // requiresPerm 可以是单个权限点，也可以是一组（满足其一即可）：
    // 拆细之后「部门管理」这类页面同时认 dept:view / dept:member / dept:manage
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
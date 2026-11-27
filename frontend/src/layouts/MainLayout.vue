<template>
  <div class="shell" :class="{ 'nav-open': mobileOpen, 'is-collapsed': collapsed }">
    <div v-if="mobileOpen" class="rail-mask" @click="mobileOpen = false"></div>

    <!-- 侧栏：会话列表（对话式产品的骨架） -->
    <aside class="rail">
      <div class="rail-head">
        <div class="brand">
          <span class="seal">知</span>
          <div class="brand-text">
            <strong>校园知问</strong>
            <span>RAG 智能问答</span>
          </div>
        </div>
      </div>

      <button type="button" class="new-chat" @click="startNewChat">
        <el-icon :size="15"><EditPen /></el-icon>
        <span>新对话</span>
      </button>

      <div class="rail-scroll">
        <p class="section-label">近期对话</p>

        <div v-if="chatStore.sessions.length" class="chat-list">
          <template v-for="group in recentGroups" :key="group.label">
            <p class="group-label">{{ group.label }}</p>
            <button
              v-for="item in group.items"
              :key="item.sessionId"
              type="button"
              class="chat-item"
              :class="{
                'is-active': String(item.sessionId) === String(chatStore.currentSessionId),
                // 生成中的会话：乐观插入的项（turns=0）或已有会话的新一轮在生成
                'is-pending': item.pending
              }"
              :title="item.title"
              @click="openSession(item)"
            >
              <span class="chat-item-text">{{ item.title }}</span>
              <span v-if="item.pending" class="chat-item-live" title="正在生成回答"></span>
            </button>
          </template>
        </div>

        <p v-else class="rail-empty">还没有对话记录</p>

        <router-link to="/chat/history" class="rail-more">
          全部记录
          <el-icon :size="11"><ArrowRight /></el-icon>
        </router-link>
      </div>

      <div class="rail-tools">
        <router-link
          v-for="item in toolNav"
          :key="item.path"
          :to="item.path"
          class="tool-item"
          :class="{ 'is-active': route.path === item.path }"
        >
          <el-icon :size="15"><component :is="item.icon" /></el-icon>
          <span>{{ item.label }}</span>
        </router-link>
      </div>

      <div class="rail-foot">
        <el-dropdown trigger="click" @command="handleCommand">
          <div class="user">
            <span class="avatar">{{ initial }}</span>
            <div class="user-text">
              <strong>{{ userStore.userInfo?.username || '用户' }}</strong>
              <span>{{ userMeta }}</span>
            </div>
            <el-icon :size="13" class="user-caret"><MoreFilled /></el-icon>
          </div>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="password">修改密码</el-dropdown-item>
              <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </aside>

    <!-- 修改密码 -->
    <el-dialog v-model="passwordVisible" title="修改密码" width="380px" append-to-body>
      <div class="pw-form">
        <el-input
          v-model="passwordForm.oldPassword"
          type="password"
          show-password
          placeholder="原密码"
          autocomplete="current-password"
        />
        <el-input
          v-model="passwordForm.newPassword"
          type="password"
          show-password
          placeholder="新密码（至少 8 位，需含字母和数字）"
          autocomplete="new-password"
        />
        <el-input
          v-model="passwordForm.confirm"
          type="password"
          show-password
          placeholder="再输一次新密码"
          autocomplete="new-password"
          @keyup.enter="submitPassword"
        />
      </div>
      <template #footer>
        <el-button @click="passwordVisible = false">取消</el-button>
        <el-button type="primary" :loading="passwordSubmitting" @click="submitPassword">确认修改</el-button>
      </template>
    </el-dialog>

    <!-- 主区 -->
    <div class="stage">
      <header class="topbar">
        <div class="topbar-left">
          <button class="icon-btn" aria-label="收起侧栏" @click="toggleNav">
            <el-icon :size="16"><Fold v-if="!collapsed" /><Expand v-else /></el-icon>
          </button>
          <span class="topbar-title">{{ topbarTitle }}</span>
        </div>

        <div class="topbar-right">
          <span class="model-chip" :title="modelTip">
            <span class="dot is-brand"></span>
            bge-m3 · {{ modelLabel }}
          </span>
        </div>
      </header>

      <main class="main">
        <router-view />
      </main>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '../stores/user'
import { logout as logoutApi } from '../api/auth'
import { useChatStore } from '../stores/chat'
import request from '../utils/request'
import { changePassword } from '../api/user'
import { ElMessage, ElNotification } from 'element-plus'

/** 页面标题：只有问答页会被后台完成提醒改写，其余页面保持默认 */
const BASE_TITLE = '校园知问 · 咸阳师范学院智能问答'
import { EditPen, ArrowRight, Guide, Collection, Folder, DataAnalysis, TrendCharts, Tickets, Monitor, Comment, Fold, Expand, MoreFilled, ChatLineSquare, OfficeBuilding, User, Key, Connection } from '@element-plus/icons-vue'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const chatStore = useChatStore()

const isCollapse = ref(false)
const compact = ref(false)
const isNarrow = ref(false)
const mobileOpen = ref(false)
let mqCompact = null
let mqNarrow = null

/**
 * 顶栏显示的对话模型。以前是写死的 "qwen2.5"，换模型后忘了改，
 * 界面上标的和实际跑的就不是一个东西了（手册里专门记过这个坑）。
 * 现在从后端读，读不到再退回一个中性文案，宁可模糊也别写错。
 */
const modelLabel = ref('本地模型')
const modelTip = ref('对话模型与向量模型都跑在本机')

// 档位文案：顶栏把当前默认档位也露出来，省得"以为在思考其实没开"
const THINK_LABEL = { off: '不思考', low: '轻度思考', medium: '中度思考', high: '深度思考' }

onMounted(async () => {
  try {
    const res = await request.get('/chat/model-info')
    if (res?.data?.chatModel) modelLabel.value = res.data.chatModel
    const level = res?.data?.thinkLevel
    if (level) modelTip.value = `${res.data.chatModel} · 默认${THINK_LABEL[level] || level}`
  } catch (e) {
    // 顶栏只是展示，取不到就算了，不影响任何功能
  }
})

// 窄屏用抽屉；桌面端折叠即整条收起，把宽度让给对话
/**
 * 侧栏是否折叠。isCollapse 是唯一的用户可控状态——
 * 旧实现把 compact（窗口 ≤1180px）也参与判断，结果 761~1180px 区间里
 * collapsed 恒为 true，汉堡按钮怎么点都展不开（width:0 + pointer-events:none），
 * 用户看起来就是「侧栏不见了」。现在 compact 只在跨越断点时给默认值（见 syncViewport）。
 */
const collapsed = computed(() => !isNarrow.value && isCollapse.value)

const toolNav = computed(() => {
  const base = [
    { path: '/navigation', label: '办事导航', icon: Guide },
    { path: '/memory', label: '我的记忆', icon: Collection },
    { path: '/feedback', label: '意见反馈', icon: Comment }
  ]
  // 菜单按权限点渲染，而不是按角色名：权限配置页把某项授给谁，谁的菜单就出现
  // 对应入口。同一角色的人可以因为账号级授权看到不同菜单（这是本功能的意义）。
  if (userStore.has('pending:answer')) {
    base.push({ path: '/pending', label: '部门答疑', icon: ChatLineSquare })
  }
  if (userStore.has('knowledge:view')) {
    base.push({ path: '/knowledge', label: '知识库管理', icon: Folder })
  }
  if (userStore.has('stats:view')) {
    base.push({ path: '/statistics', label: '数据统计', icon: DataAnalysis })
  }
  if (userStore.has('feedback:view')) {
    base.push({ path: '/answer-feedback', label: '评价看板', icon: TrendCharts })
  }
  if (userStore.has('log:view')) {
    base.push({ path: '/operation-logs', label: '操作日志', icon: Tickets })
  }
  if (userStore.has('system:view')) {
    base.push({ path: '/system', label: '系统状态', icon: Monitor })
  }
  if (userStore.has('integration:manage')) {
    base.push({ path: '/integration', label: '数据库接入', icon: Connection })
  }
  if (userStore.has('dept:manage')) {
    base.push({ path: '/departments', label: '部门管理', icon: OfficeBuilding })
  }
  if (userStore.has('user:manage')) {
    base.push({ path: '/users', label: '用户管理', icon: User })
  }
  if (userStore.has('permission:manage')) {
    base.push({ path: '/permissions', label: '权限配置', icon: Key })
  }
  return base
})

const initial = computed(() => (userStore.userInfo?.username || '用').slice(0, 1).toUpperCase())

const userMeta = computed(() => {
  const info = userStore.userInfo
  const ROLE_TEXT = {
    ADMIN: '管理员', DEPT_ADMIN: '部门管理员', REVIEWER: '审核员',
    TEACHER: '教师', AUDITOR: '观察员', STUDENT: '学生'
  }
  // 优先用后端带出的中文名：自定义角色不在下面这张表里，硬映射会把它显示成"学生"
  const role = info?.roleLabel || ROLE_TEXT[userStore.role] || userStore.role || '学生'
  return info?.studentNumber ? `${role} · ${info.studentNumber}` : role
})

// 侧栏只放最近 12 条，其余去「全部记录」看
const recentGroups = computed(() => {
  let budget = 12
  return chatStore.groupedHistory
    .map((group) => {
      const items = group.items.slice(0, Math.max(0, budget))
      budget -= items.length
      return { label: group.label, items }
    })
    .filter((group) => group.items.length > 0)
})

const topbarTitle = computed(() => {
  if (route.path === '/chat') return chatStore.currentTitle || '新对话'
  return route.meta.title || ''
})

function toggleNav() {
  if (isNarrow.value) {
    mobileOpen.value = !mobileOpen.value
  } else {
    isCollapse.value = !isCollapse.value
  }
}

function startNewChat() {
  chatStore.newChat()
  mobileOpen.value = false
  if (route.path !== '/chat' || route.query.s) {
    router.push('/chat')
  }
}

function openSession(item) {
  chatStore.openSession(item.sessionId)
  mobileOpen.value = false
  router.push({ path: '/chat', query: { s: item.sessionId } })
}

function syncViewport() {
  compact.value = mqCompact ? mqCompact.matches : false
  isNarrow.value = mqNarrow ? mqNarrow.matches : false
  if (!isNarrow.value) mobileOpen.value = false
  // 跨越 1180px 断点时切换默认态：中屏默认收起（给内容让宽度），宽屏默认展开。
  // 只在断点变化瞬间设置，之后用户用汉堡按钮切的状态不被覆盖。
  isCollapse.value = compact.value
}

onMounted(() => {
  userStore.fetchUserInfo()
  chatStore.fetchHistory()
  mqCompact = window.matchMedia('(max-width: 1180px)')
  mqNarrow = window.matchMedia('(max-width: 760px)')
  syncViewport()
  mqCompact.addEventListener('change', syncViewport)
  mqNarrow.addEventListener('change', syncViewport)
})

onUnmounted(() => {
  if (mqCompact) mqCompact.removeEventListener('change', syncViewport)
  if (mqNarrow) mqNarrow.removeEventListener('change', syncViewport)
})

/**
 * 后台回答完成提醒。
 * <p>
 * 生成跑在 store 里，用户切去历史/导航页时它不会停；等答案好了却没人知道，
 * 用户回来只会看到"咦，已经答完了"。所以这里兜底：
 * - 不在问答页：右下角通知 + 标签页标题加圆点（切到别的标签也能看到）
 * - 已经在问答页：直接清信号，答案就在眼前，不需要再提示
 */
watch(
  () => chatStore.pendingReply,
  (reply) => {
    if (!reply) return
    if (route.path === '/chat') {
      chatStore.clearPendingReply()
      return
    }
    document.title = '● 新回答 · ' + BASE_TITLE
    ElNotification({
      title: '新回答已就绪',
      message: reply.question.length > 30 ? reply.question.slice(0, 30) + '…' : reply.question,
      type: 'success',
      duration: 12000,
      position: 'bottom-right',
      onClick: () => {
        chatStore.clearPendingReply()
        router.push('/chat')
      }
    })
  }
)

// 回到问答页时清掉提示与标题圆点；immediate 保证首次加载标题就是对的
watch(
  () => route.path,
  (path) => {
    if (path === '/chat') {
      chatStore.clearPendingReply()
      document.title = BASE_TITLE
    }
  },
  { immediate: true }
)

watch(
  () => route.path,
  () => {
    mobileOpen.value = false
  }
)

async function handleCommand(command) {
  if (command === 'logout') {
    // 先让服务端把令牌版本 +1：只删本地 localStorage 对已泄露的令牌没有任何作用
    try {
      await logoutApi()
    } catch (e) {
      // 令牌已失效时登出接口也会 401，忽略即可
    }
    userStore.clearToken()
    router.push('/login')
  } else if (command === 'password') {
    passwordForm.value = { oldPassword: '', newPassword: '', confirm: '' }
    passwordVisible.value = true
  }
}

/* ---------------- 修改密码 ---------------- */

const passwordVisible = ref(false)
const passwordSubmitting = ref(false)
const passwordForm = ref({ oldPassword: '', newPassword: '', confirm: '' })

async function submitPassword() {
  const { oldPassword, newPassword, confirm } = passwordForm.value
  if (!oldPassword) return ElMessage.warning('请输入原密码')
  if (newPassword !== confirm) return ElMessage.warning('两次输入的新密码不一致')
  passwordSubmitting.value = true
  try {
    await changePassword(oldPassword, newPassword)
    passwordVisible.value = false
    ElMessage.success('密码已修改，请用新密码重新登录')
    // 旧 token 在有效期内仍然可用，必须清掉再跳登录，否则"改了密码还是登录状态"
    userStore.clearToken()
    router.push('/login')
  } catch (error) {
    // 后端把校验失败写成 400 + 具体文案，这里直接展示
    const msg = error?.response?.data?.message || error?.message || '修改失败'
    ElMessage.error(msg)
  } finally {
    passwordSubmitting.value = false
  }
}
</script>

<style scoped>
.shell {
  display: flex;
  height: 100vh;
  height: 100dvh;
  background: var(--paper);
}

/* ---- 侧栏 ---- */
.rail {
  width: 272px;
  flex: 0 0 auto;
  display: flex;
  flex-direction: column;
  background: #f2eee5;
  border-right: 1px solid var(--line);
  transition: width 0.26s cubic-bezier(0.22, 1, 0.36, 1), opacity 0.2s ease;
  overflow: hidden;
}

.shell.is-collapsed .rail {
  width: 0;
  border-right-color: transparent;
  opacity: 0;
  pointer-events: none;
}

.rail-head {
  height: 58px;
  flex: 0 0 58px;
  display: flex;
  align-items: center;
  padding: 0 18px;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
}

.seal {
  width: 28px;
  height: 28px;
  display: grid;
  place-items: center;
  border-radius: 7px;
  background: var(--brand-deep);
  color: #eaf3ef;
  font-family: var(--font-display);
  font-size: 15px;
  font-weight: 700;
}

.brand-text {
  display: flex;
  flex-direction: column;
  line-height: 1.3;
  white-space: nowrap;
}

.brand-text strong {
  font-family: var(--font-display);
  font-size: 14.5px;
  font-weight: 600;
  color: var(--ink);
  letter-spacing: 0.03em;
}

.brand-text span {
  font-size: 10.5px;
  color: var(--ink-3);
}

.new-chat {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 38px;
  margin: 4px 14px 10px;
  padding: 0 14px;
  background: var(--surface);
  border: 1px solid var(--line-strong);
  border-radius: 10px;
  color: var(--ink);
  font-family: inherit;
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  transition: border-color 0.16s ease, box-shadow 0.16s ease, transform 0.16s ease;
}

.new-chat:hover {
  border-color: #b9d2c9;
  box-shadow: 0 6px 16px -12px rgba(23, 32, 29, 0.6);
}

.new-chat:active {
  transform: translateY(1px);
}

.new-chat:focus-visible {
  outline: 2px solid var(--brand);
  outline-offset: 2px;
}

.rail-scroll {
  flex: 1;
  overflow-y: auto;
  padding: 4px 10px 12px;
}

.section-label {
  font-family: var(--font-mono);
  font-size: 10px;
  letter-spacing: 0.14em;
  text-transform: uppercase;
  color: #a29b8c;
  padding: 10px 8px 6px;
}

.section-label--gap {
  margin-top: 16px;
  border-top: 1px solid rgba(213, 204, 185, 0.6);
  padding-top: 16px;
}

.group-label {
  font-size: 10.5px;
  color: #b0a998;
  padding: 8px 8px 3px;
}

.chat-item {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 8px;
  height: 34px;
  padding: 0 9px;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: var(--ink-2);
  font-family: inherit;
  font-size: 12.5px;
  text-align: left;
  cursor: pointer;
  transition: background 0.14s ease, color 0.14s ease;
}

.chat-item:hover {
  background: rgba(255, 255, 255, 0.75);
  color: var(--ink);
}

.chat-item.is-active {
  background: var(--surface);
  color: var(--brand-deep);
  font-weight: 500;
  box-shadow: 0 1px 2px rgba(23, 32, 29, 0.05);
}

.chat-item-icon {
  flex: 0 0 13px;
  color: #b0a998;
}

.chat-item-text {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 生成中的会话：标题右侧一颗呼吸的小圆点，告诉用户「这条在跑，切走也不会丢」 */
.chat-item-live {
  flex: 0 0 7px;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--brand, #2f7d5f);
  animation: live-pulse 1.1s ease-in-out infinite;
}

@keyframes live-pulse {
  0%, 100% { opacity: 0.25; transform: scale(0.8); }
  50% { opacity: 1; transform: scale(1); }
}

.rail-empty {
  padding: 6px 9px 10px;
  font-size: 12px;
  color: #a29b8c;
}

.rail-more {
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 7px 9px;
  font-size: 11.5px;
  color: #8d8676;
}

.rail-more:hover {
  color: var(--brand);
}

.rail-tools {
  flex: 0 0 auto;
  padding: 6px 10px 8px;
  border-top: 1px solid rgba(213, 204, 185, 0.7);
}

.tool-item {
  display: flex;
  align-items: center;
  gap: 9px;
  height: 32px;
  padding: 0 9px;
  border-radius: 8px;
  color: var(--ink-2);
  font-size: 12.5px;
  transition: background 0.14s ease, color 0.14s ease;
}

.tool-item:hover {
  background: rgba(255, 255, 255, 0.75);
  color: var(--ink);
}

.tool-item.is-active {
  background: rgba(255, 255, 255, 0.9);
  color: var(--brand-deep);
  font-weight: 500;
}

.rail-foot {
  flex: 0 0 auto;
  padding: 10px 12px 12px;
  border-top: 1px solid rgba(213, 204, 185, 0.7);
}

.user {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 6px 8px;
  border-radius: 10px;
  cursor: pointer;
  transition: background 0.14s ease;
}

.user:hover {
  background: rgba(255, 255, 255, 0.75);
}

.avatar {
  width: 26px;
  height: 26px;
  flex: 0 0 26px;
  display: grid;
  place-items: center;
  border-radius: 50%;
  background: var(--brand-soft);
  color: var(--brand-deep);
  font-size: 12px;
  font-weight: 600;
}

.user-text {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  line-height: 1.3;
}

.user-text strong {
  font-size: 12.5px;
  font-weight: 500;
  color: var(--ink);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.user-text span {
  font-size: 10px;
  color: var(--ink-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.user-caret {
  color: #b0a998;
}

/* ---- 主区 ---- */
.stage {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.topbar {
  height: 56px;
  flex: 0 0 56px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 22px 0 14px;
  background: transparent;
}

.topbar-left {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.icon-btn {
  width: 30px;
  height: 30px;
  display: grid;
  place-items: center;
  border: 1px solid transparent;
  border-radius: 8px;
  background: transparent;
  color: var(--ink-3);
  cursor: pointer;
  transition: background 0.16s ease, color 0.16s ease, border-color 0.16s ease;
}

.icon-btn:hover {
  background: var(--surface);
  border-color: var(--line);
  color: var(--ink);
}

.icon-btn:focus-visible {
  outline: 2px solid var(--brand);
  outline-offset: 2px;
}

.topbar-title {
  font-size: 13px;
  color: var(--ink-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 46vw;
}

.topbar-right {
  display: flex;
  align-items: center;
  gap: 10px;
}

.model-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 24px;
  padding: 0 10px;
  border-radius: 99px;
  border: 1px solid var(--line);
  background: rgba(255, 255, 255, 0.6);
  font-family: var(--font-mono);
  font-size: 10.5px;
  letter-spacing: 0.03em;
  color: #8d8676;
}

.main {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 0 24px 20px;
}

@media (max-width: 1180px) {
  .model-chip {
    display: none;
  }
}

/* 窄屏：抽屉 */
@media (max-width: 760px) {
  .rail {
    position: fixed;
    top: 0;
    bottom: 0;
    left: 0;
    z-index: 40;
    width: 276px;
    transform: translateX(-100%);
    opacity: 0;
    transition: transform 0.26s cubic-bezier(0.22, 1, 0.36, 1), opacity 0.2s ease;
    box-shadow: 0 24px 60px -30px rgba(16, 35, 30, 0.55);
    pointer-events: auto;
  }

  .shell.nav-open .rail {
    transform: none;
    opacity: 1;
    pointer-events: auto;
  }

  .rail-mask {
    position: fixed;
    inset: 0;
    z-index: 30;
    background: rgba(16, 35, 30, 0.34);
    animation: mask-in 0.18s ease both;
  }

  .main {
    padding: 0 12px 12px;
  }

  .topbar {
    padding: 0 12px 0 8px;
  }

  .topbar-title {
    max-width: 62vw;
  }
}

@keyframes mask-in {
  from {
    opacity: 0;
  }
  to {
    opacity: 1;
  }
}

/* 修改密码弹窗：三个输入框竖排 */
.pw-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
</style>

<template>
  <AuthShell>
    <div class="form-head">
      <p class="form-eyebrow">Sign in</p>
      <h2>登录工作台</h2>
      <p class="form-sub">使用学号或管理员账号进入</p>
    </div>

    <el-form ref="formRef" :model="form" :rules="rules" label-width="0" class="auth-form">
      <el-form-item prop="username">
        <el-input
          v-model="form.username"
          placeholder="用户名 / 学号"
          prefix-icon="User"
          size="large"
        />
      </el-form-item>

      <el-form-item prop="password">
        <el-input
          v-model="form.password"
          type="password"
          placeholder="登录密码"
          prefix-icon="Lock"
          size="large"
          show-password
          @keyup.enter="handleLogin"
        />
      </el-form-item>

      <el-button
        type="primary"
        size="large"
        class="submit"
        :loading="loading"
        @click="handleLogin"
      >
        进入系统
      </el-button>

      <div class="form-link">
        还没有账号？
        <router-link to="/register">注册一个</router-link>
      </div>
    </el-form>

    <div class="demo">
      <span class="demo-label">演示账号</span>
      <button type="button" class="demo-btn" @click="fillDemo('admin')">
        管理员 · admin
      </button>
      <button type="button" class="demo-btn" @click="fillDemo('zhangsan')">
        学生 · zhangsan
      </button>
      <span class="demo-pwd mono">密码 123456</span>
    </div>
  </AuthShell>
</template>

<script setup>
import { ref, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AuthShell from '../../components/AuthShell.vue'
import { login } from '../../api/auth'
import { useUserStore } from '../../stores/user'

const router = useRouter()
const userStore = useUserStore()
const formRef = ref()
const loading = ref(false)

const form = reactive({
  username: '',
  password: ''
})

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

function fillDemo(username) {
  form.username = username
  form.password = '123456'
}

async function handleLogin() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  loading.value = true
  try {
    const res = await login(form)
    userStore.setToken(res.data.token, res.data.role, res.data.permissions || [])
    ElMessage.success('登录成功')
    router.push('/')
  } catch (error) {
    console.error('登录失败', error)
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.form-head {
  margin-bottom: 28px;
}

.form-eyebrow {
  font-family: var(--font-mono);
  font-size: 11px;
  letter-spacing: 0.16em;
  text-transform: uppercase;
  color: var(--brand);
  margin-bottom: 10px;
}

.form-head h2 {
  font-size: 27px;
  font-weight: 600;
}

.form-sub {
  margin-top: 7px;
  font-size: 13px;
  color: var(--ink-3);
}

.auth-form :deep(.el-form-item) {
  margin-bottom: 16px;
}

.auth-form :deep(.el-input__wrapper) {
  padding: 4px 12px;
  border-radius: 10px;
}

.submit {
  width: 100%;
  height: 44px;
  margin-top: 4px;
  font-size: 14.5px;
  letter-spacing: 0.02em;
}

.form-link {
  margin-top: 18px;
  text-align: center;
  font-size: 13px;
  color: var(--ink-3);
}

.form-link a {
  color: var(--brand);
  font-weight: 500;
  border-bottom: 1px solid rgba(26, 107, 92, 0.35);
  padding-bottom: 1px;
}

.form-link a:hover {
  border-bottom-color: var(--brand);
}

.demo {
  margin-top: 30px;
  padding-top: 18px;
  border-top: 1px dashed var(--line-strong);
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.demo-label {
  width: 100%;
  font-family: var(--font-mono);
  font-size: 11px;
  letter-spacing: 0.1em;
  text-transform: uppercase;
  color: var(--ink-3);
  margin-bottom: 2px;
}

.demo-btn {
  height: 28px;
  padding: 0 11px;
  border: 1px solid var(--line);
  border-radius: 99px;
  background: var(--surface);
  color: var(--ink-2);
  font-size: 12px;
  font-family: inherit;
  cursor: pointer;
  transition: border-color 0.16s ease, background 0.16s ease, color 0.16s ease;
}

.demo-btn:hover {
  border-color: var(--brand);
  background: var(--brand-soft);
  color: var(--brand-deep);
}

.demo-btn:focus-visible {
  outline: 2px solid var(--brand);
  outline-offset: 2px;
}

.demo-pwd {
  color: var(--ink-3);
}
</style>

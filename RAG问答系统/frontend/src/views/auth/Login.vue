<template>
  <AuthShell>
    <div class="form-head">
      <h2>登录</h2>
    </div>

    <el-form ref="formRef" :model="form" :rules="rules" label-width="0" class="auth-form">
      <el-form-item prop="username">
        <label class="field-label">用户名 / 学号</label>
        <el-input
          v-model="form.username"
          placeholder="请输入"
          prefix-icon="User"
          size="large"
        />
      </el-form-item>

      <el-form-item prop="password">
        <label class="field-label">密码</label>
        <el-input
          v-model="form.password"
          type="password"
          placeholder="请输入"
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
  margin-bottom: 26px;
}

.form-head h2 {
  font-size: 28px;
  font-weight: 500;
  letter-spacing: -0.02em;
}


.auth-form :deep(.el-form-item) {
  margin-bottom: var(--s-4);
}

.auth-form :deep(.el-input__wrapper) {
  padding: 4px 12px;
  border-radius: var(--r-sm);
}

.submit {
  width: 100%;
  height: 46px;
  margin-top: 4px;
  font-size: var(--t-body);
}

.form-link {
  margin-top: var(--s-4);
  text-align: center;
  font-size: var(--t-small);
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








.field-label {
  display: block;
  width: 100%;
  margin-bottom: 6px;
  font-size: var(--t-label);
  color: var(--ink-2);
}

.field-label {
  display: block;
  width: 100%;
  margin-bottom: 6px;
  font-size: var(--t-label);
  color: var(--ink-2);
}
</style>

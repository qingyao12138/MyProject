<template>
  <AuthShell>
    <div class="form-head">
      <p class="form-eyebrow">Create account</p>
      <h2>注册账号</h2>
      <p class="form-sub">注册后默认开通学生权限</p>
    </div>

    <el-form ref="formRef" :model="form" :rules="rules" label-width="0" class="auth-form">
      <el-form-item prop="username">
        <el-input
          v-model="form.username"
          placeholder="用户名"
          prefix-icon="User"
          size="large"
        />
      </el-form-item>

      <el-form-item prop="password">
        <el-input
          v-model="form.password"
          type="password"
          placeholder="密码（至少 6 位）"
          prefix-icon="Lock"
          size="large"
          show-password
        />
      </el-form-item>

      <el-form-item prop="studentNumber">
        <el-input
          v-model="form.studentNumber"
          placeholder="学号（选填）"
          prefix-icon="Tickets"
          size="large"
        />
      </el-form-item>

      <el-form-item prop="email">
        <el-input
          v-model="form.email"
          placeholder="邮箱（选填）"
          prefix-icon="Message"
          size="large"
        />
      </el-form-item>

      <el-button
        type="primary"
        size="large"
        class="submit"
        :loading="loading"
        @click="handleRegister"
      >
        创建账号
      </el-button>

      <div class="form-link">
        已有账号？
        <router-link to="/login">返回登录</router-link>
      </div>
    </el-form>
  </AuthShell>
</template>

<script setup>
import { ref, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AuthShell from '../../components/AuthShell.vue'
import { register } from '../../api/auth'

const router = useRouter()
const formRef = ref()
const loading = ref(false)

const form = reactive({
  username: '',
  password: '',
  studentNumber: '',
  email: ''
})

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, message: '密码至少6位', trigger: 'blur' }
  ]
}

async function handleRegister() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  loading.value = true
  try {
    await register(form)
    ElMessage.success('注册成功')
    router.push('/login')
  } catch (error) {
    console.error('注册失败', error)
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.form-head {
  margin-bottom: 26px;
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
  margin-bottom: 14px;
}

.auth-form :deep(.el-input__wrapper) {
  padding: 4px 12px;
  border-radius: 10px;
}

.submit {
  width: 100%;
  height: 44px;
  margin-top: 6px;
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
</style>

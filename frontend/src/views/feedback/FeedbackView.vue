<template>
  <div class="page">
    <header class="page-head">
      <div>
        <h2 class="head-title">意见反馈</h2>
      </div>

      <div v-if="canSubmit" class="panel-actions">
        <el-button type="primary" @click="showSubmitDialog">
          <el-icon class="btn-icon"><EditPen /></el-icon>
          提交反馈
        </el-button>
      </div>
    </header>

    <section class="panel">
      <div class="panel-head">
        <span class="panel-title">
          反馈列表
          <small>共 {{ feedbackList.length }} 条</small>
        </span>
        <el-button text class="refresh" @click="fetchList">刷新</el-button>
      </div>

      <el-table v-if="feedbackList.length" :data="feedbackList" v-loading="loading">
        <el-table-column prop="username" label="用户" width="120">
          <template #default="{ row }">
            {{ row.username || '—' }}
          </template>
        </el-table-column>

        <el-table-column prop="question" label="相关问题" min-width="260" show-overflow-tooltip />

        <el-table-column prop="type" label="类型" width="120">
          <template #default="{ row }">
            <span class="chip">{{ row.type }}</span>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="120">
          <template #default="{ row }">
            <span class="status">
              <span class="dot" :class="statusDot(row.status)"></span>
              {{ row.statusText }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="提交时间" width="180">
          <template #default="{ row }">
            <span class="mono time">{{ formatTime(row.createTime) }}</span>
          </template>
        </el-table-column>

        <!-- 「处理/忽略」是运营动作：没有 feedback:handle 的人不该看到，
             否则普通用户在自己的反馈上也能点到，一点就是 403 -->
        <el-table-column v-if="canHandle" label="操作" width="150" align="right">
          <template #default="{ row }">
            <div class="row-actions">
              <el-button
                v-if="row.status === 0"
                type="primary"
                link
                @click="handleFeedback(row.id, 1)"
              >
                处理
              </el-button>
              <el-button v-if="row.status === 0" link class="muted-link" @click="handleFeedback(row.id, 2)">
                忽略
              </el-button>
              <span v-if="row.status !== 0" class="muted done">已归档</span>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <div v-else-if="!loading" class="blank">暂时没有反馈记录。</div>
    </section>

    <!-- 提交反馈 -->
    <el-dialog v-model="submitVisible" title="提交反馈" width="500">
      <el-form :model="submitForm" label-width="86px">
        <el-form-item label="相关问题" required>
          <el-input v-model="submitForm.question" placeholder="哪一次提问的回答有问题？" />
        </el-form-item>
        <el-form-item label="反馈类型" required>
          <el-select v-model="submitForm.type" placeholder="请选择反馈类型" style="width: 100%">
            <el-option label="回答错误" value="回答错误" />
            <el-option label="信息过期" value="信息过期" />
            <el-option label="信息缺失" value="信息缺失" />
            <el-option label="其他" value="其他" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="submitVisible = false">取消</el-button>
        <el-button type="primary" @click="handleSubmit">提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { EditPen } from '@element-plus/icons-vue'
import { getFeedbackList, submitFeedback, handleFeedback as handleFeedbackApi } from '../../api/feedback'
import { useUserStore } from '../../stores/user'

const userStore = useUserStore()
// 提交与处理是两个权限点：普通用户只有 submit，运营才有 handle
const canSubmit = computed(() => userStore.has('feedback:submit'))
const canHandle = computed(() => userStore.has('feedback:handle'))

const loading = ref(false)
const feedbackList = ref([])
const submitVisible = ref(false)

const submitForm = reactive({
  question: '',
  type: ''
})

onMounted(() => {
  fetchList()
})

async function fetchList() {
  loading.value = true
  try {
    const res = await getFeedbackList()
    feedbackList.value = res.data
  } catch (error) {
    console.error('获取反馈列表失败', error)
  } finally {
    loading.value = false
  }
}

function showSubmitDialog() {
  submitForm.question = ''
  submitForm.type = ''
  submitVisible.value = true
}

async function handleSubmit() {
  if (!submitForm.question || !submitForm.type) {
    ElMessage.error('请填写完整信息')
    return
  }
  try {
    await submitFeedback(submitForm)
    ElMessage.success('提交成功')
    submitVisible.value = false
    fetchList()
  } catch (error) {
    console.error('提交失败', error)
  }
}

async function handleFeedback(id, status) {
  try {
    await handleFeedbackApi(id, status)
    ElMessage.success('操作成功')
    fetchList()
  } catch (error) {
    console.error('操作失败', error)
  }
}

function statusDot(status) {
  if (status === 0) return 'is-warn'
  if (status === 1) return 'is-ok'
  return ''
}

function formatTime(time) {
  if (!time) return '—'
  return new Date(time).toLocaleString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit'
  })
}
</script>

<style scoped>
.btn-icon {
  margin-right: 4px;
}

.refresh {
  color: var(--ink-3);
  font-size: 12.5px;
}

.status {
  display: inline-flex;
  align-items: center;
  font-size: 12.5px;
}

.time {
  color: var(--ink-3);
  font-size: 11.5px;
}

.row-actions {
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 2px;
}

.muted-link {
  color: var(--ink-3);
}

.done {
  font-size: 12px;
}
</style>

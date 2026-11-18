<template>
  <div class="page">
    <header class="page-head">
      <div>
        <p class="eyebrow">Memory</p>
        <h2 class="head-title">我的记忆</h2>
        <p class="head-sub">
          这里存的是「关于你本人」的长期信息，换会话、关掉页面都还在，问答时会自动带上。
          一次对话里说过的话由会话上下文负责，不进这里。
        </p>
      </div>

      <div class="panel-actions">
        <el-button type="primary" @click="showAdd = !showAdd">
          <el-icon class="btn-icon"><Plus /></el-icon>
          手动添加
        </el-button>
      </div>
    </header>

    <section v-if="showAdd" class="panel add-panel">
      <div class="add-row">
        <el-select v-model="draft.kind" class="kind-select" placeholder="类型">
          <el-option label="身份" value="profile" />
          <el-option label="目标" value="goal" />
          <el-option label="偏好" value="preference" />
          <el-option label="其他" value="fact" />
        </el-select>
        <el-input
          v-model="draft.content"
          class="add-input"
          placeholder="例如：我是 2023 级计算机学院的学生，在准备考研"
          maxlength="200"
          show-word-limit
          @keyup.enter="submit"
        />
        <el-button :loading="saving" @click="submit">保存</el-button>
      </div>
      <p class="add-hint">也可以直接在对话里说「记住：……」，效果一样。</p>
    </section>

    <section class="panel">
      <div class="panel-head">
        <span class="panel-title">
          记忆条目
          <small>{{ memories.length }} items</small>
        </span>
        <div class="head-tools">
          <el-button text class="refresh" @click="fetchList">刷新</el-button>
          <el-button v-if="memories.length" text class="danger" @click="clearAll">全部清空</el-button>
        </div>
      </div>

      <div v-loading="loading" class="memory-grid">
        <article v-for="item in memories" :key="item.id" class="memory-card">
          <div class="card-top">
            <span class="chip chip--brand">{{ kindLabel(item.kind) }}</span>
            <el-button text class="del" @click="remove(item)">
              <el-icon><Delete /></el-icon>
            </el-button>
          </div>
          <p class="card-content">{{ item.content }}</p>
          <p class="card-meta">
            <span>命中 {{ item.hitCount || 0 }} 次</span>
            <span>{{ formatTime(item.createTime) }}</span>
          </p>
          <p v-if="item.sourceQuestion" class="card-source">来自：{{ item.sourceQuestion }}</p>
        </article>

        <div v-if="!loading && !memories.length" class="empty">
          <p class="empty-title">还没有记住任何东西</p>
          <p class="empty-sub">
            试着问一句「我是 2023 级计算机学院的，想了解考研报名流程」，系统会把身份记下来，
            下次换会话提问时它还记得。
          </p>
        </div>
      </div>
    </section>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Delete, Plus } from '@element-plus/icons-vue'
import { addMemory, clearMemories, deleteMemory, listMemories } from '../../api/memory'

const memories = ref([])
const loading = ref(false)
const saving = ref(false)
const showAdd = ref(false)
const draft = reactive({ kind: 'profile', content: '' })

const KIND_LABEL = {
  profile: '身份',
  goal: '目标',
  preference: '偏好',
  fact: '其他'
}

function kindLabel(kind) {
  return KIND_LABEL[kind] || '其他'
}

function formatTime(value) {
  if (!value) return ''
  return String(value).replace('T', ' ').slice(0, 16)
}

async function fetchList() {
  loading.value = true
  try {
    const res = await listMemories()
    memories.value = res.data || []
  } catch (error) {
    ElMessage.error('加载记忆失败')
  } finally {
    loading.value = false
  }
}

async function submit() {
  const content = draft.content.trim()
  if (!content) {
    ElMessage.warning('先写点内容')
    return
  }
  saving.value = true
  try {
    await addMemory(content, draft.kind)
    draft.content = ''
    showAdd.value = false
    ElMessage.success('已记住')
    await fetchList()
  } catch (error) {
    ElMessage.error(error.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function remove(item) {
  try {
    await ElMessageBox.confirm(`忘记「${item.content}」？`, '删除记忆', { type: 'warning' })
  } catch {
    return
  }
  try {
    await deleteMemory(item.id)
    memories.value = memories.value.filter((memory) => memory.id !== item.id)
    ElMessage.success('已忘记')
  } catch (error) {
    ElMessage.error('删除失败')
  }
}

async function clearAll() {
  try {
    await ElMessageBox.confirm('这会清空全部记忆，问答将不再带入你的个人信息。', '清空记忆', {
      type: 'warning'
    })
  } catch {
    return
  }
  try {
    await clearMemories()
    memories.value = []
    ElMessage.success('已清空')
  } catch (error) {
    ElMessage.error('清空失败')
  }
}

onMounted(fetchList)
</script>

<style scoped>
.add-panel {
  margin-bottom: 18px;
}

.add-row {
  display: flex;
  gap: 10px;
  align-items: center;
}

.kind-select {
  width: 120px;
  flex: none;
}

.add-input {
  flex: 1;
}

.add-hint {
  margin: 10px 0 0;
  font-size: 12px;
  color: var(--ink-3, #6b7a75);
}

.head-tools {
  display: flex;
  align-items: center;
  gap: 4px;
}

.head-tools .danger {
  color: #b85c38;
}

.memory-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 14px;
  min-height: 120px;
}

.memory-card {
  border: 1px solid var(--line, rgba(23, 32, 29, 0.1));
  border-radius: 12px;
  padding: 14px 16px;
  background: #fff;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.card-top .del {
  color: var(--ink-3, #6b7a75);
  padding: 2px 6px;
}

.card-content {
  margin: 0;
  font-size: 14px;
  line-height: 1.65;
  color: var(--ink, #17201d);
}

.card-meta {
  margin: 0;
  display: flex;
  justify-content: space-between;
  font-size: 11px;
  letter-spacing: 0.08em;
  color: var(--ink-3, #6b7a75);
}

.card-source {
  margin: 0;
  font-size: 11px;
  color: var(--ink-3, #6b7a75);
  border-top: 1px dashed var(--line, rgba(23, 32, 29, 0.1));
  padding-top: 8px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.empty {
  grid-column: 1 / -1;
  text-align: center;
  padding: 40px 20px 28px;
}

.empty-title {
  margin: 0 0 6px;
  font-family: var(--font-serif, serif);
  font-size: 17px;
  color: var(--ink, #17201d);
}

.empty-sub {
  margin: 0;
  font-size: 13px;
  line-height: 1.7;
  color: var(--ink-3, #6b7a75);
}
</style>

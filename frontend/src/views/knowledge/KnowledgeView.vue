<template>
  <div class="page">
    <header class="page-head">
      <div>
        <h2 class="head-title">知识库管理</h2>
        <p class="head-sub">上传、审核与检索范围管理</p>
      </div>

      <div v-if="canUpload" class="panel-actions">
        <el-upload
          :show-file-list="false"
          :before-upload="beforeUpload"
          :http-request="handleUpload"
        >
          <el-button type="primary" :loading="uploading">
            <el-icon class="btn-icon"><Upload /></el-icon>
            {{ uploading ? '解析入库中…' : '上传文档' }}
          </el-button>
        </el-upload>
      </div>
    </header>

    <!-- 处理链路：让人知道文档进去以后发生了什么 -->
    <ol class="pipeline">
      <li>
        <span class="pipeline-no mono">01</span>
        <div><strong>解析</strong><span>按格式分流：PDF 用 PDFBox（表格走 tabula）、Excel 用 POI、扫描件走 OCR，其余交给 Tika</span></div>
      </li>
      <li>
        <span class="pipeline-no mono">02</span>
        <div><strong>切片</strong><span>按条文结构切，单块不超过 400 字，不设重叠</span></div>
      </li>
      <li>
        <span class="pipeline-no mono">03</span>
        <div><strong>审核</strong><span>管理员确认后发布</span></div>
      </li>
      <li>
        <span class="pipeline-no mono">04</span>
        <div><strong>向量化</strong><span>bge-m3 → pgVector</span></div>
      </li>
    </ol>

    <!-- 待补资料：把评价看板的差评归并结果搬到补文档的地方，
         运营不用在两个页面之间来回切 -->
    <section v-if="gaps.length" class="panel gap-panel">
      <div class="panel-head">
        <span class="panel-title">
          待补资料
          <small>{{ gaps.length }} 类问题答不好</small>
        </span>
        <div class="gap-actions">
          <el-button text @click="copyGapList">复制清单</el-button>
          <router-link to="/answer-feedback" class="gap-link">完整看板</router-link>
        </div>
      </div>
      <p class="gap-hint">
        来自用户「没帮助」评价的归并结果，次数越多越该优先补资料。补完上传即可进入检索。
      </p>
      <ul class="gap-list">
        <li v-for="gap in gaps.slice(0, 8)" :key="gap.question">
          <span class="badge">{{ gap.total }}</span>
          <span class="gap-q">{{ gap.question }}</span>
          <span class="gap-reason">{{ gap.reasons || '—' }}</span>
        </li>
      </ul>
    </section>

    <section class="panel">
      <div class="panel-head">
        <span class="panel-title">
          文档列表
          <small>共 {{ total }} 份</small>
        </span>
        <el-button text class="refresh" @click="fetchDocuments">刷新</el-button>
      </div>

      <!-- 数据范围：部门管理员只对本部门文档有操作权，
           列表默认全库可见，但必须让人一眼分清"哪些能管、哪些只能看" -->
      <div v-if="myDeptId" class="doc-toolbar">
        <el-radio-group v-model="scope" size="small" @change="handleScopeChange">
          <el-radio-button value="">全部</el-radio-button>
          <el-radio-button value="mine">本部门</el-radio-button>
          <el-radio-button value="global">全校共享</el-radio-button>
        </el-radio-group>
        <span class="scope-note">
          你属于「{{ myDeptName }}」：只能审核与删除本部门上传的文档，其余为只读。
        </span>
      </div>

      <el-table v-if="documentList.length" :data="documentList" v-loading="loading">
        <el-table-column label="文档" min-width="280">
          <template #default="{ row }">
            <div class="doc">
              <span class="doc-mark">
                <el-icon :size="15"><Document /></el-icon>
              </span>
              <div class="doc-text">
                <span class="doc-name">{{ row.filename }}</span>
                <span v-if="row.source" class="doc-source mono">{{ row.source }}</span>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column prop="uploaderName" label="上传者" width="130">
          <template #default="{ row }">
            {{ row.uploaderName || '—' }}
          </template>
        </el-table-column>

        <el-table-column label="归属" width="140">
          <template #default="{ row }">
            <el-tag v-if="row.departmentName" size="small" effect="plain">
              {{ row.departmentName }}
            </el-tag>
            <el-tag v-else size="small" type="info" effect="plain">全校共享</el-tag>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="130">
          <template #default="{ row }">
            <span class="status">
              <span class="dot" :class="statusDot(row.status)"></span>
              {{ row.statusText }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="上传时间" width="180">
          <template #default="{ row }">
            <span class="mono time">{{ formatTime(row.createTime) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="190" align="right">
          <template #default="{ row }">
            <div class="row-actions">
              <template v-if="(canReview || canDelete) && row.editable">
                <el-button
                  v-if="canReview && row.status !== 1"
                  type="primary"
                  link
                  @click="handleReview(row.id, 1)"
                >
                  通过
                </el-button>
                <el-button
                  v-if="canReview && row.status === 0"
                  link
                  class="warn-link"
                  @click="handleReview(row.id, 2)"
                >
                  拒绝
                </el-button>
                <el-button v-if="canDelete" type="danger" link @click="handleDelete(row.id)">
                  删除
                </el-button>
              </template>
              <span v-else class="readonly-tag">{{ row.editable ? '只读' : '无权限' }}</span>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <div v-if="total > pageSize" class="pager">
        <el-pagination
          layout="prev, pager, next, total"
          :total="total"
          :page-size="pageSize"
          :current-page="currentPage"
          @current-change="handlePageChange"
        />
      </div>

      <!-- 只有真的一条都没有时才提示。原来的条件挂在分页器的 v-else 上，
           total ≤ pageSize 时会在有数据的表格下面再显示一句"知识库还是空的" -->
      <div v-else-if="!loading && !documentList.length" class="blank">
        <template v-if="scope === 'mine'">本部门还没有上传过文档。</template>
        <template v-else-if="scope === 'global'">没有未归属部门的文档。</template>
        <template v-else>知识库还是空的。上传一份 PDF 或 Word，审核通过后就能被提问检索到。</template>
      </div>
    </section>
  </div>
</template>

<script setup>
import { ref, onMounted, computed } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Upload, Document } from '@element-plus/icons-vue'
import { getDocumentList, uploadDocument, reviewDocument, deleteDocument } from '../../api/knowledge'
import { useUserStore } from '../../stores/user'
import { getAnswerFeedbackGaps } from '../../api/feedback'

// 按钮按权限点显示（与后端 SecurityConfig 的 PERM: 规则一一对应）。
// 前端隐藏只是体验，越权请求仍会被后端 403 —— 即使有人改 localStorage 把按钮改出来。
const userStore = useUserStore()
const canReview = computed(() => userStore.has('knowledge:review'))
const canDelete = computed(() => userStore.has('knowledge:delete'))
const canUpload = computed(() => userStore.has('knowledge:upload'))
// 待补资料来自评价看板接口，需要 feedback:view；部门管理员没有这个权限，
// 不判断就会在页面顶部弹一条「没有权限」的红字提示
const canViewFeedback = computed(() => userStore.has('feedback:view'))

const loading = ref(false)
const uploading = ref(false)
const documentList = ref([])
const gaps = ref([])
// 文档列表分页：库里有 2 万篇，原来一次全量返回，打开管理页要白屏十几秒
const total = ref(0)
const currentPage = ref(1)
const pageSize = ref(20)

// 数据范围筛选：'' 全部 / mine 本部门 / global 全校共享。
// 学生看不到这个筛选条（没有部门），部门管理员与超管按需使用。
const scope = ref('')
const myDeptId = computed(() => userStore.userInfo?.departmentId || null)
const myDeptName = computed(() => userStore.userInfo?.departmentName || '本部门')

onMounted(() => {
  fetchDocuments()
  if (canViewFeedback.value) {
    fetchGaps()
  }
})

/**
 * 拉缺口清单。失败不影响主流程——补文档的知识库页就算看不到清单也能正常用。
 */
async function fetchGaps() {
  try {
    const res = await getAnswerFeedbackGaps()
    gaps.value = (res.data || []).slice(0, 20)
  } catch (error) {
    console.error('获取待补资料清单失败', error)
  }
}

/** 复制成可勾选的待办清单，方便贴到会议记录或任务系统里分工 */
async function copyGapList() {
  const text = gaps.value
    .map((gap, i) => `${i + 1}. [${gap.total}次] ${gap.question}${gap.reasons ? '（' + gap.reasons + '）' : ''}`)
    .join('\n')
  try {
    await navigator.clipboard.writeText('待补资料清单（按差评次数排序）\n' + text)
    ElMessage.success('已复制 ' + gaps.value.length + ' 条')
  } catch (error) {
    ElMessage.warning('复制失败，请手动选择文本')
  }
}

async function fetchDocuments() {
  loading.value = true
  try {
    const res = await getDocumentList({
      page: currentPage.value,
      size: pageSize.value,
      scope: scope.value || undefined
    })
    documentList.value = res.data?.records || []
    total.value = res.data?.total || 0
    // 删掉当前页最后一条后，回退一页，避免停在空白页
    if (documentList.value.length === 0 && currentPage.value > 1) {
      currentPage.value -= 1
      await fetchDocuments()
    }
  } catch (error) {
    console.error('获取文档列表失败', error)
  } finally {
    loading.value = false
  }
}

function handleScopeChange() {
  currentPage.value = 1
  fetchDocuments()
}

function handlePageChange(page) {
  currentPage.value = page
  fetchDocuments()
}

function beforeUpload(file) {
  // 与后端 KnowledgeServiceImpl.ALLOWED_EXTENSIONS 对齐（五轮审计 P2-1：
  // 旧实现按 MIME 过滤，浏览器对 md/csv 的 type 常为空，导致语料主力格式
  // 被前端拦掉；且 50MB 上限与后端 30MB 不一致，超限会变成 500）。
  // 按扩展名而不是 MIME：浏览器的 file.type 跨浏览器不可靠，扩展名才是
  // 前后端唯一一致的判断依据。
  const allowedExt = [
    'pdf', 'doc', 'docx', 'txt', 'md', 'xls', 'xlsx', 'csv',
    'ppt', 'pptx', 'json'
  ]
  const ext = (file.name.split('.').pop() || '').toLowerCase()

  if (!allowedExt.includes(ext)) {
    ElMessage.error('只支持 PDF、Word、Excel、PPT、TXT、MD、CSV、JSON 文件')
    return false
  }

  if (file.size > 30 * 1024 * 1024) {
    ElMessage.error('文件大小不能超过30MB')
    return false
  }

  return true
}

async function handleUpload(options) {
  uploading.value = true
  try {
    await uploadDocument(options.file)
    ElMessage.success('上传成功，等待审核')
    fetchDocuments()
  } catch (error) {
    console.error('上传失败', error)
  } finally {
    uploading.value = false
  }
}

async function handleReview(id, status) {
  const text = status === 1 ? '通过' : '拒绝'
  try {
    await ElMessageBox.confirm(`确定要${text}该文档吗？`, '文档审核', {
      confirmButtonText: text,
      cancelButtonText: '取消'
    })
    await reviewDocument(id, status)
    ElMessage.success(`已${text}`)
    fetchDocuments()
  } catch (error) {
    if (error !== 'cancel') {
      console.error('审核失败', error)
    }
  }
}

async function handleDelete(id) {
  try {
    await ElMessageBox.confirm(
      '删除后该文档及其向量都会被清理，问答中将不再引用。此操作不可恢复。',
      '删除文档',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
    await deleteDocument(id)
    ElMessage.success('删除成功')
    fetchDocuments()
  } catch (error) {
    if (error !== 'cancel') {
      console.error('删除失败', error)
    }
  }
}

function statusDot(status) {
  if (status === 0) return 'is-warn'
  if (status === 1) return 'is-ok'
  if (status === 2) return 'is-danger'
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

/* 处理链路 */
.pipeline {
  list-style: none;
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 1px;
  margin-bottom: 18px;
  background: var(--line);
  border: 1px solid var(--line);
  border-radius: var(--r-md);
  overflow: hidden;
}

.pipeline li {
  display: flex;
  gap: 10px;
  align-items: flex-start;
  padding: 13px 16px;
  background: var(--paper-2);
}

.pipeline-no {
  font-size: 10px;
  color: #b6beb8;
  letter-spacing: 0.08em;
  padding-top: 2px;
}

.pipeline strong {
  display: block;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--ink);
}

.pipeline span:not(.pipeline-no) {
  display: block;
  margin-top: 1px;
  font-size: 11px;
  color: #96a09a;
}

.refresh {
  color: var(--ink-3);
  font-size: 12.5px;
}

.doc-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  padding: 0 0 12px;
}

.scope-note {
  font-size: 12px;
  color: var(--ink-3);
}

.doc {
  display: flex;
  align-items: center;
  gap: 10px;
}

.doc-mark {
  width: 28px;
  height: 28px;
  flex: 0 0 28px;
  display: grid;
  place-items: center;
  border-radius: 7px;
  background: var(--paper-2);
  border: 1px solid var(--line);
  color: var(--ink-3);
}

.doc-text {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.doc-name {
  font-size: 13.5px;
  color: var(--ink);
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.doc-source {
  font-size: 10.5px;
  color: #a3aca6;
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
  gap: 2px;
}

.warn-link {
  color: var(--warn);
}

@media (max-width: 900px) {
  .pipeline {
    grid-template-columns: 1fr 1fr;
  }
}

/* 待补资料面板 */
.gap-panel {
  border-color: rgba(180, 67, 47, 0.25);
}

.gap-actions {
  display: flex;
  align-items: center;
  gap: 14px;
}

.gap-link {
  font-size: 12px;
  color: var(--brand);
  text-decoration: none;
}

.gap-link:hover {
  text-decoration: underline;
}

.gap-hint {
  margin: -4px 0 10px;
  font-size: 12px;
  color: #8d968f;
}

.gap-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.gap-list li {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 10px;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: var(--surface);
}

.gap-q {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
}

.gap-reason {
  flex: 0 0 auto;
  font-size: 11.5px;
  color: #9aa39d;
}
.readonly-tag { font-size: 12px; color: var(--el-text-color-tertiary); }
</style>

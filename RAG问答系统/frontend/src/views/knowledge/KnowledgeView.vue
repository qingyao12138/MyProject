<template>
  <div class="page">
    <header class="page-head">
      <div>
        <h2 class="head-title">知识库管理</h2>
      </div>

      <div v-if="canUpload" class="panel-actions">
        <!-- 超管/学校管理员：一个入口里既能挑文件，也能整目录上传 -->
        <el-button v-if="canBatchUpload" type="primary" @click="openBatch">
          <el-icon class="btn-icon"><Upload /></el-icon>
          上传
        </el-button>
        <el-upload
          v-else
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
      <!-- 选文件夹用的原生目录选择：浏览器只能拿到相对路径，上传由后端解析入库 -->
      <input
        ref="folderInput"
        type="file"
        webkitdirectory
        directory
        multiple
        hidden
        @change="onFolderPick"
      />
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

    <!-- 运维：影响全库的操作，按权限点逐个显示。
         没有对应权限的人不显示，免得点了才吃 403 -->
    <section v-if="canOps" class="panel ops-panel">
      <div class="panel-head">
        <span class="panel-title">
          运维
          <small>影响全库，执行前先确认</small>
        </span>
      </div>
      <div class="ops-list">
        <div v-if="canReindex" class="ops-item">
          <div class="ops-text">
            <strong>重建向量索引</strong>
            <span>换过向量模型、或批量导入后索引不全时用；全库重跑，耗时从几分钟到几十分钟</span>
          </div>
          <el-button :loading="opsLoading.reindex" @click="runReindex">开始重建</el-button>
        </div>
        <div v-if="canSummary" class="ops-item">
          <div class="ops-text">
            <strong>重算文档摘要</strong>
            <span>给还没有摘要的文档补一层粗粒度索引，可反复执行、断点续跑</span>
          </div>
          <el-button :loading="opsLoading.summary" @click="runSummaries">开始重算</el-button>
        </div>
        <div v-if="canCache" class="ops-item">
          <div class="ops-text">
            <strong>清理检索缓存</strong>
            <span>绕过接口直接改了库、或要测真实耗时的时候清一下</span>
          </div>
          <el-button :loading="opsLoading.cache" @click="runClearCache">清理缓存</el-button>
        </div>
        <div v-if="canTrace" class="ops-item">
          <div class="ops-text">
            <strong>检索调试</strong>
            <span>输入一个问题，看各阶段命中了哪些文档，定位「该召回却没召回」的原因</span>
          </div>
          <el-button @click="openTrace">开始追踪</el-button>
        </div>
      </div>
    </section>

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
        <div class="list-actions">
          <!-- 勾选后才出现：避免空按钮误导，也让人知道选中了几条 -->
          <template v-if="canDelete && selectedIds.length">
            <span class="sel-count">已选 {{ selectedIds.length }} 份</span>
            <el-button
              type="danger"
              plain
              size="small"
              :loading="batchDeleting"
              @click="handleBatchDelete"
            >
              <el-icon class="btn-icon"><Delete /></el-icon>
              批量删除
            </el-button>
            <el-button text size="small" @click="clearSelection">取消选择</el-button>
          </template>
          <el-button text class="refresh" @click="fetchDocuments">刷新</el-button>
        </div>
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

      <el-table
        v-if="documentList.length"
        ref="tableRef"
        :data="documentList"
        v-loading="loading"
        row-key="id"
        @selection-change="onSelectionChange"
      >
        <!-- 批量删除：只有能删的人看到勾选列；无权限/非本部门的行不可勾选，
             避免用户选了却删不掉（后端也会再拦一次） -->
        <el-table-column v-if="canDelete" type="selection" width="46" :selectable="selectableRow" />
        <el-table-column label="文档" min-width="280">
          <template #default="{ row }">
            <div class="doc">
              <span class="doc-mark">
                <el-icon :size="15"><Document /></el-icon>
              </span>
              <div class="doc-text">
                <button type="button" class="doc-name is-link" @click="openReader(row)">
                  {{ row.filename }}
                </button>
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

        <el-table-column label="操作" width="220" align="right">
          <template #default="{ row }">
            <div class="row-actions">
              <el-button link class="read-link" @click="openReader(row)">阅读</el-button>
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

    <!-- 检索调试：结果就是一段 JSON，直接原样展示，不做过多的可视化 -->
    <el-dialog v-model="traceVisible" title="检索链路追踪" width="760px" top="8vh">
      <div class="trace-bar">
        <el-input
          v-model="traceQuestion"
          placeholder="输入要诊断的问题，例如：转专业需要什么条件"
          @keyup.enter="runTrace"
        />
        <el-button type="primary" :loading="traceLoading" @click="runTrace">运行</el-button>
      </div>
      <pre v-if="traceResult" class="trace-result">{{ traceResult }}</pre>
      <p v-else class="note" style="margin: 10px 2px 0">
        追踪直接调用检索服务，不走意图识别与查询改写，看到的才是检索本身的损失。
      </p>
      <template #footer>
        <el-button @click="traceVisible = false">关闭</el-button>
      </template>
    </el-dialog>


    <!-- 阅读：把入库时的分块原文拼回来展示 -->
    <el-dialog
      v-model="readerVisible"
      :title="readerData?.filename || '文档阅读'"
      width="860px"
      top="5vh"
      append-to-body
    >
      <div v-if="readerLoading" v-loading="true" class="reader-loading"></div>
      <template v-else-if="readerData">
        <p class="reader-meta">
          <span v-if="readerData.source">{{ readerData.source }}</span>
          <span>{{ readerData.chunkCount }} 个分块</span>
          <span v-if="readerData.truncated" class="reader-cut">内容较长，仅显示前 12 万字符</span>
        </p>
        <pre class="reader-body">{{ readerData.content || '（这篇文档没有正文）' }}</pre>
      </template>
      <template #footer>
        <el-button @click="readerVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <!-- 上传：选文件或选整个文件夹，逐个上传并显示进度 -->
    <el-dialog
      v-model="batchVisible"
      title="上传资料"
      width="660px"
      :close-on-click-modal="false"
      :show-close="!batchRunning"
      :close-on-press-escape="!batchRunning"
    >
      <div
        class="drop-zone"
        :class="{ 'is-over': dropOver, 'is-disabled': batchRunning }"
        @click="pickFiles"
        @dragover.prevent="dropOver = true"
        @dragleave.prevent="dropOver = false"
        @drop.prevent="onDrop"
      >
        <el-icon :size="20"><UploadFilled /></el-icon>
        <p>把文件或整个文件夹拖到这里，或<strong>点击选择文件</strong></p>
        <span>支持 PDF / Word / Excel / PPT / TXT / MD / CSV / JSON，单个不超过 30MB</span>
      </div>

      <div class="pick-actions">
        <el-button :disabled="batchRunning" @click="pickFiles">
          <el-icon class="btn-icon"><Document /></el-icon>
          选择文件
        </el-button>
        <el-button :disabled="batchRunning" @click="pickFolder">
          <el-icon class="btn-icon"><FolderOpened /></el-icon>
          选择文件夹
        </el-button>
      </div>

      <input ref="fileInput" type="file" multiple hidden :accept="acceptExt" @change="onPick" />

      <p v-if="collecting" class="batch-more">正在读取文件夹…</p>

      <div v-if="queue.length" class="batch-list">
        <div class="batch-head">
          <span>共 {{ queue.length }} 个文件</span>
          <span class="batch-overall">已完成 {{ doneCount }} · 失败 {{ failCount }}</span>
        </div>
        <div v-for="item in visibleQueue" :key="item.key" class="batch-row">
          <span class="batch-name" :title="item.relPath || item.name">
            {{ item.relPath || item.name }}
          </span>
          <el-progress
            class="batch-bar"
            :percentage="item.percent"
            :stroke-width="6"
            :show-text="false"
            :status="item.state === 'error' ? 'exception' : item.state === 'done' ? 'success' : undefined"
          />
          <span class="batch-state" :class="'is-' + item.state" :title="item.error">
            {{ stateText(item) }}
          </span>
          <el-button v-if="!batchRunning" text class="batch-remove" @click="removeItem(item)">
            移除
          </el-button>
        </div>
        <p v-if="hiddenCount" class="batch-more">
          还有 {{ hiddenCount }} 个文件未在列表显示，上传时会一并处理
        </p>
      </div>

      <el-checkbox v-model="batchAutoApprove" :disabled="batchRunning" class="batch-opt">
        上传后直接发布（跳过审核）
      </el-checkbox>

      <template #footer>
        <el-button @click="batchVisible = false" :disabled="batchRunning">关闭</el-button>
        <el-button
          type="primary"
          :loading="batchRunning"
          :disabled="!queue.some((i) => i.state === 'pending')"
          @click="startBatch"
        >
          {{ batchRunning ? `上传中 ${doneCount}/${runningTotal}` : '开始上传' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted, computed } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Upload, UploadFilled, Document, FolderOpened, Delete } from '@element-plus/icons-vue'
import {
  getDocumentList, getDocumentContent, uploadDocument, reviewDocument, deleteDocument, deleteDocuments,
  reindexVectors, buildSummaries, clearKnowledgeCache, traceRetrieval
} from '../../api/knowledge'
import { useUserStore } from '../../stores/user'
import { getAnswerFeedbackGaps } from '../../api/feedback'

// 按钮按权限点显示（与后端 SecurityConfig 的 PERM: 规则一一对应）。
// 前端隐藏只是体验，越权请求仍会被后端 403 —— 即使有人改 localStorage 把按钮改出来。
const userStore = useUserStore()
const canReview = computed(() => userStore.has('knowledge:review'))
const canDelete = computed(() => userStore.has('knowledge:delete'))
const canUpload = computed(() => userStore.has('knowledge:upload'))
// 批量上传只开给超级管理员与学校管理员：能一次传几十份，也能顺手跳过审核。
// 其他有 knowledge:upload 的角色仍用原来的单文件上传。
const canBatchUpload = computed(
  () => canUpload.value && ['ADMIN', 'SCHOOL_ADMIN'].includes(userStore.role)
)
// 待补资料来自评价看板接口，需要 feedback:view；部门管理员没有这个权限，
// 不判断就会在页面顶部弹一条「没有权限」的红字提示
const canViewFeedback = computed(() => userStore.has('feedback:view'))
// 运维区按点显示：给了哪个权限就出现哪个按钮
const canReindex = computed(() => userStore.has('knowledge:reindex'))
const canSummary = computed(() => userStore.has('knowledge:summary'))
const canCache = computed(() => userStore.has('knowledge:cache'))
const canTrace = computed(() => userStore.has('knowledge:trace'))
const canOps = computed(() => canReindex.value || canSummary.value || canCache.value || canTrace.value)

const loading = ref(false)
const uploading = ref(false)
const documentList = ref([])
const gaps = ref([])
// 文档列表分页：库里有 2 万篇，原来一次全量返回，打开管理页要白屏十几秒
const total = ref(0)
const currentPage = ref(1)
const pageSize = ref(20)

// 批量删除：勾选当前页里「可删除」的行，一次提交给后端
const tableRef = ref(null)
const selection = ref([])
const batchDeleting = ref(false)
const selectedIds = computed(() => selection.value.map((row) => row.id))
// 只有「可编辑」（本部门上传，或超管）的行才能勾选——只读行勾了也会被后端拒
function selectableRow(row) {
  return !!row.editable
}
function onSelectionChange(rows) {
  selection.value = rows
}
function clearSelection() {
  selection.value = []
  tableRef.value?.clearSelection()
}

// 数据范围筛选：'' 全部 / mine 本部门 / global 全校共享。
// 学生看不到这个筛选条（没有部门），部门管理员与超管按需使用。
const scope = ref('')
const myDeptId = computed(() => userStore.userInfo?.departmentId || null)
const myDeptName = computed(() => userStore.userInfo?.departmentName || '本部门')


/* ---------------- 批量上传（多选文件，逐个上传并显示进度） ---------------- */

const ALLOWED_EXT = ['pdf', 'doc', 'docx', 'txt', 'md', 'xls', 'xlsx', 'csv', 'ppt', 'pptx', 'json']
const MAX_SIZE = 30 * 1024 * 1024
const acceptExt = ALLOWED_EXT.map((e) => '.' + e).join(',')

const batchVisible = ref(false)
const batchRunning = ref(false)
const batchAutoApprove = ref(true)
const dropOver = ref(false)
const fileInput = ref(null)
const folderInput = ref(null)
const collecting = ref(false)
// 一次选整个语料库可能有上千个文件，列表只渲染前 300 行，
// 剩下的照常上传——不然 DOM 直接把页面卡死
const VISIBLE_LIMIT = 300
// 每一项：{ key, file, name, relPath, size, percent, state, error }
// state: pending 等待 / uploading 上传中 / parsing 解析入库 / done 成功 / error 失败
const queue = ref([])

// 计数用累加变量而不是每次 filter：选一个上万文件的目录时，
// 「已完成/失败」如果靠遍历整个队列重算，每上传一个都会把主线程拖住
const doneCount = ref(0)
const failCount = ref(0)
const runningTotal = ref(0)
const visibleQueue = computed(() => queue.value.slice(0, VISIBLE_LIMIT))
const hiddenCount = computed(() => Math.max(0, queue.value.length - VISIBLE_LIMIT))

function openBatch() {
  batchVisible.value = true
}

/** 选文件夹：浏览器会弹出系统目录选择框，选完把里面的文件整批带进来 */
function pickFolder() {
  if (batchRunning.value) return
  folderInput.value?.click()
}

async function onFolderPick(e) {
  const files = Array.from(e.target.files || [])
  e.target.value = ''
  if (!files.length) {
    ElMessage.info('这个文件夹里没有文件')
    return
  }
  batchVisible.value = true
  collecting.value = true
  // 先把「正在读取」画出来，再读文件——大目录读起来要一会儿，
  // 不给反馈会让人以为点了没反应
  await new Promise((resolve) => setTimeout(resolve, 30))
  addFiles(files)
  collecting.value = false
  if (!queue.value.length) {
    ElMessage.info('所选文件夹里没有可上传的文件（支持 PDF / Word / Excel / PPT / TXT / MD / CSV / JSON）')
    return
  }
  if (queue.value.length > 200) {
    ElMessage.warning(`共 ${queue.value.length} 个文件，会依次上传，耗时较长，可分批选择目录`)
  }
}

function pickFiles() {
  if (batchRunning.value) return
  fileInput.value?.click()
}

function onPick(e) {
  addFiles(Array.from(e.target.files || []))
  // 清空 value，否则同一个文件再选一次不会触发 change
  e.target.value = ''
}

function onDrop(e) {
  dropOver.value = false
  if (batchRunning.value) return
  const dt = e.dataTransfer
  if (!dt) return
  // 拖进来可能是文件，也可能是文件夹：webkitGetAsEntry 能拿到目录句柄，
  // 递归读一遍，文件夹里的文件才会出现在列表里
  const entries = Array.from(dt.items || [])
    .map((item) => (item.webkitGetAsEntry ? item.webkitGetAsEntry() : null))
    .filter(Boolean)

  if (!entries.length) {
    addFiles(Array.from(dt.files || []))
    return
  }
  collectEntries(entries)
}

async function collectEntries(entries) {
  collecting.value = true
  await new Promise((resolve) => setTimeout(resolve, 20))
  const files = []
  for (const entry of entries) {
    await walkEntry(entry, files)
  }
  addFiles(files)
  collecting.value = false
  if (files.length && queue.value.length > 200) {
    ElMessage.warning(`共 ${queue.value.length} 个文件，会依次上传，耗时较长，可分批上传`)
  }
}

function walkEntry(entry, out) {
  return new Promise((resolve) => {
    if (entry.isFile) {
      entry.file(
        (file) => {
          out.push(file)
          resolve()
        },
        () => resolve()
      )
      return
    }
    if (!entry.isDirectory) {
      resolve()
      return
    }
    const reader = entry.createReader()
    const readBatch = () => {
      reader.readEntries(
        async (batch) => {
          if (!batch.length) {
            resolve()
            return
          }
          for (const child of batch) {
            await walkEntry(child, out)
          }
          readBatch()
        },
        () => resolve()
      )
    }
    readBatch()
  })
}

function addFiles(files) {
  if (!files.length) return
  const rejected = []
  // 去重用 Set：整个语料库可能有上万个文件，逐个 some() 扫队列是 O(n²)，
  // 直接卡死页面（实测选根目录时界面半天没反应，用户以为「点了没后续」）
  const existing = new Set(queue.value.map((i) => i.key))
  const additions = []
  for (const file of files) {
    const ext = (file.name.split('.').pop() || '').toLowerCase()
    if (!ALLOWED_EXT.includes(ext)) {
      rejected.push(`${file.name}：格式不支持`)
      continue
    }
    if (file.size > MAX_SIZE) {
      rejected.push(`${file.name}：超过 30MB`)
      continue
    }
    const key = `${file.webkitRelativePath || file.name}-${file.size}-${file.lastModified}`
    if (existing.has(key)) continue
    existing.add(key)
    additions.push({
      key,
      file,
      name: file.name,
      // 选文件夹时带上相对路径，重名文件（各部门都有“通知.md”）能区分开
      relPath: file.webkitRelativePath || '',
      size: file.size,
      percent: 0,
      state: 'pending',
      error: ''
    })
  }
  if (additions.length) {
    // 一次性并入，避免逐条 push 触发 N 次响应式更新
    queue.value = queue.value.concat(additions)
  }
  if (rejected.length) {
    ElMessage.warning(`已跳过 ${rejected.length} 个文件：${rejected[0]}${rejected.length > 1 ? ' 等' : ''}`)
  }
}

function removeItem(item) {
  queue.value = queue.value.filter((i) => i.key !== item.key)
}

function stateText(item) {
  switch (item.state) {
    case 'uploading':
      return `上传中 ${item.percent}%`
    case 'parsing':
      return '解析入库…'
    case 'done':
      return '已完成'
    case 'error':
      return '失败'
    default:
      return '等待'
  }
}

/**
 * 逐个上传：一个文件一个请求，前端拿 onUploadProgress 的字节进度。
 * 不用一次 multipart 塞几十个文件——那样只有一个总进度条，
 * 看不出是哪一个卡住；而且单个失败会带崩整批。
 */
async function startBatch() {
  const pending = queue.value.filter((i) => i.state === 'pending')
  if (!pending.length) return
  batchRunning.value = true
  doneCount.value = 0
  failCount.value = 0
  runningTotal.value = pending.length
  let ok = 0
  let failed = 0

  for (const item of pending) {
    item.state = 'uploading'
    item.percent = 0
    try {
      await uploadDocument(item.file, {
        autoApprove: batchAutoApprove.value,
        onProgress: (p) => {
          // 字节传完就进入解析阶段：PDF/Tika 解析 + 切片 + 向量化还要等一会儿
          if (p >= 100) {
            item.state = 'parsing'
            item.percent = 90
          } else {
            item.percent = Math.min(85, Math.round(p * 0.85))
          }
        }
      })
      item.state = 'done'
      item.percent = 100
      ok += 1
      doneCount.value += 1
    } catch (error) {
      item.state = 'error'
      item.percent = 100
      item.error = error?.response?.data?.message || error?.message || '上传失败'
      failed += 1
      failCount.value += 1
    }
  }

  batchRunning.value = false
  if (ok) {
    ElMessage.success(`已上传 ${ok} 个文件${failed ? `，${failed} 个失败` : ''}`)
    await fetchDocuments()
  } else if (failed) {
    ElMessage.error(`${failed} 个文件上传失败`)
  }
}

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

async function handleBatchDelete() {
  const ids = selectedIds.value
  if (!ids.length) return
  try {
    await ElMessageBox.confirm(
      `已选中 ${ids.length} 份文档，删除后这些文档及其向量都会被清理，问答中将不再引用。此操作不可恢复。`,
      '批量删除',
      { type: 'warning', confirmButtonText: `删除 ${ids.length} 份`, cancelButtonText: '取消' }
    )
  } catch (error) {
    if (error === 'cancel') return
    throw error
  }

  batchDeleting.value = true
  try {
    const res = await deleteDocuments(ids)
    const data = res.data || {}
    const deleted = data.deleted || 0
    const failed = data.failed || []
    if (failed.length) {
      // 部分成功：把失败原因说清楚（多半是越权或已被别人删掉）
      ElMessage.warning(`成功删除 ${deleted} 份，${failed.length} 份未删除：${failed[0].reason}`)
    } else {
      ElMessage.success(`已删除 ${deleted} 份文档`)
    }
    clearSelection()
    fetchDocuments()
  } catch (error) {
    console.error('批量删除失败', error)
  } finally {
    batchDeleting.value = false
  }
}

/* ---------------- 阅读 ---------------- */

const readerVisible = ref(false)
const readerLoading = ref(false)
const readerData = ref(null)

async function openReader(row) {
  readerVisible.value = true
  readerLoading.value = true
  readerData.value = null
  try {
    const res = await getDocumentContent(row.id)
    readerData.value = res.data
  } catch (e) {
    // 拦截器已提示（文档不存在 / 无权限）
    readerVisible.value = false
  } finally {
    readerLoading.value = false
  }
}

/* ---------------- 运维 ---------------- */

const opsLoading = reactive({ reindex: false, summary: false, cache: false })
const traceVisible = ref(false)
const traceQuestion = ref('')
const traceLoading = ref(false)
const traceResult = ref('')

/** 把后端返回的几个统计字段拼成一句人话，字段不全时退回"完成" */
function opsSummary(data, seconds) {
  const parts = []
  if (data?.documents != null) parts.push(`${data.documents} 篇文档`)
  if (data?.chunks != null) parts.push(`${data.chunks} 个分块`)
  if (data?.processed != null) parts.push(`${data.processed} 篇`)
  if (data?.cleared != null) parts.push(`${data.cleared} 条缓存`)
  if (seconds != null) parts.push(`耗时 ${seconds} 秒`)
  return parts.length ? `已完成：${parts.join('、')}` : '已完成'
}

async function runReindex() {
  try {
    await ElMessageBox.confirm(
      '将把全库分块重新向量化，期间检索会变慢，耗时从几分钟到几十分钟。确定继续？',
      '重建向量索引',
      { type: 'warning', confirmButtonText: '开始重建', cancelButtonText: '取消' }
    )
  } catch (error) {
    return
  }
  opsLoading.reindex = true
  const started = Date.now()
  try {
    const res = await reindexVectors()
    const cost = res.data?.costMs != null
      ? Math.round(res.data.costMs / 1000)
      : Math.round((Date.now() - started) / 1000)
    ElMessage.success(opsSummary(res.data, cost))
  } catch (error) {
    // 拦截器已提示（超时也走这里）
  } finally {
    opsLoading.reindex = false
  }
}

async function runSummaries() {
  opsLoading.summary = true
  const started = Date.now()
  try {
    const res = await buildSummaries()
    const cost = Math.round((Date.now() - started) / 1000)
    ElMessage.success(opsSummary(res.data, cost))
  } catch (error) {
    // 拦截器已提示
  } finally {
    opsLoading.summary = false
  }
}

async function runClearCache() {
  opsLoading.cache = true
  try {
    const res = await clearKnowledgeCache()
    ElMessage.success(opsSummary(res.data))
  } catch (error) {
    // 拦截器已提示
  } finally {
    opsLoading.cache = false
  }
}

function openTrace() {
  traceResult.value = ''
  traceVisible.value = true
}

async function runTrace() {
  const question = traceQuestion.value.trim()
  if (!question) {
    ElMessage.warning('先输入一个问题')
    return
  }
  traceLoading.value = true
  try {
    const res = await traceRetrieval(question)
    traceResult.value = JSON.stringify(res.data, null, 2)
  } catch (error) {
    traceResult.value = ''
  } finally {
    traceLoading.value = false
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

/* 批量上传 */
.drop-zone {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 26px 18px;
  text-align: center;
  border: 1px dashed var(--line);
  border-radius: 12px;
  background: var(--paper-2);
  cursor: pointer;
  transition: border-color 0.16s ease, background 0.16s ease;
}
.drop-zone:hover,
.drop-zone.is-over {
  border-color: var(--brand);
  background: var(--brand-tint);
}
.drop-zone.is-disabled {
  cursor: not-allowed;
  opacity: 0.6;
}
.drop-zone .el-icon {
  color: var(--brand);
}
.drop-zone p {
  margin: 0;
  font-size: 13.5px;
  color: var(--ink-2);
}
.drop-zone p strong {
  color: var(--brand-deep);
}
.drop-zone span {
  font-size: 11.5px;
  line-height: 1.6;
  color: var(--ink-3);
}
.pick-actions {
  display: flex;
  justify-content: center;
  gap: 10px;
  margin-top: 12px;
}

.batch-list {
  margin-top: 14px;
  max-height: 268px;
  overflow-y: auto;
  border: 1px solid var(--line);
  border-radius: 10px;
}
.batch-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 12px;
  font-size: 12px;
  color: var(--ink-3);
  background: var(--paper-2);
}
.batch-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 12px;
  border-top: 1px solid var(--line);
}
.batch-name {
  flex: 0 0 46%;
  overflow: hidden;
  font-size: 12.5px;
  color: var(--ink-2);
  text-overflow: ellipsis;
  white-space: nowrap;
}
.batch-more {
  margin: 0;
  padding: 8px 12px;
  border-top: 1px solid var(--line);
  font-size: 11.5px;
  color: var(--ink-3);
}
.batch-bar {
  flex: 1;
}
.batch-state {
  flex: none;
  width: 78px;
  font-size: 11.5px;
  color: var(--ink-3);
  text-align: right;
}
.batch-state.is-done {
  color: var(--brand-deep);
}
.batch-state.is-error {
  color: #c0554d;
}
.batch-remove {
  flex: none;
  padding: 0 2px;
  font-size: 12px;
  color: var(--ink-3);
}
.batch-opt {
  margin-top: 12px;
}

@media (max-width: 640px) {
  .batch-name {
    flex-basis: 34%;
  }
  .batch-state {
    width: 64px;
  }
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

/* 文档列表标题栏右侧的操作区：批量删除按钮 + 已选计数 */
.list-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}
.list-actions .btn-icon {
  margin-right: 4px;
}
.sel-count {
  font-size: 12.5px;
  color: var(--brand-deep);
  white-space: nowrap;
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
.doc-name.is-link {
  padding: 0;
  border: none;
  background: transparent;
  text-align: left;
  cursor: pointer;
  transition: color 0.16s ease;
}
.doc-name.is-link:hover {
  color: var(--brand-deep);
  text-decoration: underline;
  text-underline-offset: 2px;
}

/* 阅读弹窗 */
.reader-loading {
  height: 220px;
}
.reader-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 14px;
  margin: 0 0 10px;
  font-size: 12px;
  color: var(--ink-3);
}
.reader-cut {
  color: #c0554d;
}
.reader-body {
  max-height: 62vh;
  margin: 0;
  padding: 16px 18px;
  overflow-y: auto;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: var(--paper-2);
  font-family: inherit;
  font-size: 13.5px;
  line-height: 1.9;
  color: var(--ink-2);
  white-space: pre-wrap;
  /* 正文里有长 URL、Windows 路径这类“没有空格的长 token”，
     只靠 word-break: break-word 在 Chrome 里仍会把容器撑破，必须允许任意处断行 */
  overflow-wrap: anywhere;
  word-break: break-word;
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

/* 运维区 */
.ops-panel { margin-bottom: 18px; }
.ops-list { display: grid; gap: 2px; padding: 8px 10px 12px; }
.ops-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 9px 10px;
  border-radius: 8px;
  transition: background 0.14s ease;
}
.ops-item:hover { background: var(--paper-2); }
.ops-text { display: flex; flex-direction: column; gap: 2px; min-width: 0; }
.ops-text strong { font-size: 13px; font-weight: 600; color: var(--ink); }
.ops-text span { font-size: 12px; line-height: 1.6; color: var(--ink-3); }

.trace-bar { display: flex; gap: 10px; }
.trace-result {
  margin-top: 12px;
  max-height: 52vh;
  overflow: auto;
  padding: 12px 14px;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: var(--paper-2);
  font-family: var(--font-mono);
  font-size: 11.5px;
  line-height: 1.6;
  color: var(--ink-2);
}
</style>

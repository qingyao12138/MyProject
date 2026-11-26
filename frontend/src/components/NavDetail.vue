<template>
  <div class="sheet">
    <header class="sheet-head">
      <div class="sheet-title">
        <h3>{{ item.title }}</h3>
        <span v-if="item.department" class="dept">{{ item.department }}</span>
      </div>

      <dl class="facts">
        <div v-if="item.contact">
          <dt>联系方式</dt>
          <dd>{{ item.contact }}</dd>
        </div>
        <div v-if="item.source">
          <dt>依据</dt>
          <dd>{{ item.source }}</dd>
        </div>
      </dl>
    </header>

    <div class="sheet-body">
      <section v-if="steps.length" class="block">
        <h4>办理步骤</h4>
        <ol class="steps">
          <li v-for="(step, i) in steps" :key="i">
            <span class="n">{{ i + 1 }}</span>
            <span class="t">{{ step }}</span>
          </li>
        </ol>
      </section>

      <section v-if="materials.length" class="block">
        <h4>所需材料</h4>
        <ul class="materials">
          <li v-for="(m, i) in materials" :key="i">
            <el-icon :size="13"><Check /></el-icon>
            <span>{{ m }}</span>
          </li>
        </ul>
      </section>
    </div>

    <footer class="sheet-foot">
      <el-button v-if="admin" text class="del" @click="$emit('remove', item)">删除事项</el-button>
      <el-button type="primary" @click="$emit('ask', item)">就这个流程提问</el-button>
    </footer>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { Check } from '@element-plus/icons-vue'

const props = defineProps({
  item: { type: Object, required: true },
  admin: { type: Boolean, default: false }
})
defineEmits(['ask', 'remove'])

/** 步骤/材料在库里是「一行一项」的纯文本 */
function parseLines(text) {
  if (!text) return []
  return String(text)
    .split(/\r?\n/)
    .map((line) => line.replace(/^\s*\d+\s*[.、)．]\s*/, '').trim())
    .filter(Boolean)
}

const steps = computed(() => parseLines(props.item.steps))
const materials = computed(() => parseLines(props.item.materials))
</script>

<style scoped>
.sheet {
  display: flex;
  flex-direction: column;
  height: 100%;
}

.sheet-head {
  padding: 26px 30px 20px;
  border-bottom: 1px solid var(--line);
}

.sheet-title {
  display: flex;
  align-items: baseline;
  gap: 12px;
  flex-wrap: wrap;
}

.sheet-title h3 {
  font-family: var(--font-display);
  font-size: 24px;
  font-weight: 600;
  letter-spacing: 0.01em;
  color: var(--ink);
}

.dept {
  font-size: 12.5px;
  color: var(--brand);
  background: var(--brand-soft);
  border-radius: 99px;
  padding: 3px 10px;
  white-space: nowrap;
}

.facts {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 32px;
  margin-top: 16px;
}

.facts div {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.facts dt {
  font-size: 12.5px;
  color: var(--ink-3);
}

.facts dd {
  margin: 0;
  font-size: 13px;
  color: var(--ink-2);
}

.sheet-body {
  flex: 1;
  padding: 8px 30px 26px;
}

.block {
  margin-top: 24px;
}

.block h4 {
  font-size: 12.5px;
  font-weight: 600;
  letter-spacing: 0.04em;
  color: var(--ink-3);
  margin-bottom: 12px;
}

.steps {
  list-style: none;
  counter-reset: none;
}

.steps li {
  display: flex;
  gap: 14px;
  padding: 10px 0;
  border-bottom: 1px solid var(--line);
}

.steps li:last-child {
  border-bottom: none;
}

.steps .n {
  flex: none;
  width: 20px;
  font-family: var(--font-display);
  font-size: 14px;
  line-height: 1.7;
  color: var(--brand);
}

.steps .t {
  font-size: 13.5px;
  line-height: 1.75;
  color: var(--ink-2);
}

.materials {
  list-style: none;
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(180px, 1fr));
  gap: 8px 16px;
}

.materials li {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 13px;
  color: var(--ink-2);
}

.materials .el-icon {
  color: var(--brand);
  flex: none;
}

.sheet-foot {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 16px 30px 22px;
  border-top: 1px solid var(--line);
}

.sheet-foot .el-button:last-child {
  margin-left: auto;
}

.del {
  padding-left: 0;
  color: var(--ink-3);
}

.del:hover {
  color: var(--danger);
  background: transparent;
}

@media (max-width: 640px) {
  .sheet-head,
  .sheet-body,
  .sheet-foot {
    padding-left: 18px;
    padding-right: 18px;
  }
}
</style>

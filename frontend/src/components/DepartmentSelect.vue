<script setup>
/**
 * 部门下拉（按机构分类分组）。
 *
 * 为什么抽成组件：部门选择出现在 4 个地方（问答页提交待解答、用户新建/改角色、
 * 部门管理弹窗），分组逻辑只在组件里写一次；哪个部门属于哪个分类由后端给出
 * （category / categoryLabel），这里不做硬编码映射。
 *
 * 数据由父组件负责加载（加载时机各页不同：有的打开弹窗才拉，有的展开下拉才拉），
 * 组件只按 category 分组展示；未分类的部门归进「其他」，保证任何数据都不丢。
 */
import { computed } from 'vue'

const props = defineProps({
  modelValue: { type: [Number, String], default: null },
  /** 部门数组：{ id, name, category, categoryLabel }，顺序即展示顺序 */
  options: { type: Array, default: () => [] },
  placeholder: { type: String, default: '请选择部门' },
  clearable: { type: Boolean, default: true },
  filterable: { type: Boolean, default: true },
  size: { type: String, default: 'default' },
  width: { type: String, default: '100%' },
  /** 检索建议的部门 id，选项文字会加「（建议）」后缀（问答页拒答场景用） */
  suggestedId: { type: [Number, String], default: null }
})

const emit = defineEmits(['update:modelValue', 'visible-change'])

/** 分组顺序即后端排序（党群→行政→教学→教辅→附属），同名分类聚合为一条组标题 */
const groups = computed(() => {
  const map = new Map()
  for (const d of props.options) {
    const code = d.category || 'OTHER'
    if (!map.has(code)) {
      map.set(code, {
        code,
        label: d.categoryLabel || (code === 'OTHER' ? '其他' : code),
        items: []
      })
    }
    map.get(code).items.push(d)
  }
  return [...map.values()]
})

function optionLabel(dept) {
  const base = dept.id === props.suggestedId ? `${dept.name}（建议）` : dept.name
  return base
}
</script>

<template>
  <el-select
    :model-value="modelValue"
    :placeholder="placeholder"
    :clearable="clearable"
    :filterable="filterable"
    :size="size"
    :style="{ width }"
    @update:model-value="(v) => emit('update:modelValue', v)"
    @visible-change="(v) => emit('visible-change', v)"
  >
    <el-option-group v-for="group in groups" :key="group.code" :label="group.label">
      <el-option
        v-for="d in group.items"
        :key="d.id"
        :value="d.id"
        :label="optionLabel(d)" />
    </el-option-group>
  </el-select>
</template>

<style scoped>
/* 分组标题加粗浅色：让「教学机构」「行政机构」这类组头与选项拉开层级 */
:deep(.el-select-group__title) {
  font-weight: 600;
  color: var(--el-text-color-secondary);
  padding-left: 18px;
}
</style>

<script setup>
/**
 * 部门级联选择：先选机构分类（党群/行政/教学/教辅/附属），再选该分类下的部门。
 *
 * 为什么用级联而不是分组下拉：分组下拉一次性平铺 49 条（含 5 个组头），
 * 仍然要滚很久；级联先展示 6 个分类，点开后才出现该分类下的几个部门——
 * 选择路径与官网「机构设置」栏目一致。
 *
 * 对父组件的接口与普通下拉完全一致：
 *   v-model 是部门 id（emitPath: false，只提交叶子值），
 *   options / placeholder / clearable / filterable / size / width / suggestedId 同前。
 * 三处使用方（问答页提交待解答、用户新建/改角色）因此不用改一行代码。
 */
import { computed } from 'vue'

const props = defineProps({
  modelValue: { type: [Number, String], default: null },
  /** 部门数组：{ id, name, category, categoryLabel }，顺序即展示顺序 */
  options: { type: Array, default: () => [] },
  placeholder: { type: String, default: '先选分类，再选部门' },
  clearable: { type: Boolean, default: true },
  filterable: { type: Boolean, default: true },
  size: { type: String, default: 'default' },
  width: { type: String, default: '100%' },
  /** 检索建议的部门 id，其选项文字带「（建议）」后缀（问答页拒答场景用） */
  suggestedId: { type: [Number, String], default: null }
})

const emit = defineEmits(['update:modelValue', 'visible-change'])

/**
 * emitPath: false —— v-model 只拿叶子值（部门 id），父组件逻辑不用变；
 * expandTrigger: 'click' —— 点分类再出部门，比 hover 触发明确，
 *   尤其触屏/触控板上 hover 误触会导致还没看清就切走了。
 */
const cascaderProps = { emitPath: false, expandTrigger: 'click' }

/** 部门数组 → 级联树 [{ value: 分类码, label: 分类中文名, children: [部门] }] */
const tree = computed(() => {
  const map = new Map()
  for (const d of props.options) {
    const code = d.category || 'OTHER'
    if (!map.has(code)) {
      map.set(code, {
        value: code,
        label: d.categoryLabel || (code === 'OTHER' ? '其他' : code),
        children: []
      })
    }
    map.get(code).children.push({
      value: d.id,
      label: d.id === props.suggestedId ? `${d.name}（建议）` : d.name
    })
  }
  return [...map.values()]
})
</script>

<template>
  <el-cascader
    :model-value="modelValue"
    :options="tree"
    :props="cascaderProps"
    :placeholder="placeholder"
    :clearable="clearable"
    :filterable="filterable"
    :size="size"
    :style="{ width }"
    @update:model-value="(v) => emit('update:modelValue', v)"
    @visible-change="(v) => emit('visible-change', v)"
  />
</template>

<style scoped>
/* 级联面板里分类是父节点、部门是子节点，Element Plus 自带缩进与箭头，无需额外样式 */
</style>

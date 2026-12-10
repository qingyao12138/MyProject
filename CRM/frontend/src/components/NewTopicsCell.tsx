import { Space, Tag, Typography } from "antd";
import type { Activity } from "../api/types";
import { useDict } from "../stores/auth";
import { DictText } from "./DictText";
import { EllipText } from "./EllipText";
import { CHECKLIST_COLOR } from "./tagMaps";

/** 话题 code → 中文文案（字典未加载时回退 code，避免露空白）。 */
export function topicLabel(code: string): string {
  const hit = useDict.getState().options("comm_checklist").find((o) => o.value === code);
  return hit?.label ?? code;
}

/**
 * 后端会把空 content 兜底填成「话题拼接文本」（列 NOT NULL），
 * 此时 content 与标签区完全重复，不再重复展示；只有真正的补充说明才返回。
 */
export function contentExtra(row: Activity): string | null {
  const content = (row as unknown as { content?: string | null }).content;
  if (!content || content === "未填写") return null;
  const joined = (row.checklist || []).map(topicLabel).join("、");
  return content === joined ? null : content;
}

/**
 * R16：跟进「沟通内容」单元 —— 只显示本轮新增话题（上一轮已聊过的由后端 new_topics 剔除），
 * 末尾附累计讨论进度 N/20。跟进表、客户/联系人「跟进记录」弹窗统一复用，保证口径与样式一致。
 * R16-4：话题标签不再折叠（+N），全部平铺并由单元格宽度自适应换行。
 */
export function NewTopicsCell({
  row,
  showProgress = true,
}: {
  row: Activity;
  showProgress?: boolean;
}) {
  const list = Array.isArray(row.new_topics) ? row.new_topics : row.checklist || [];
  const total = row.progress ?? (row.checklist?.length ?? 0);
  const progress = showProgress ? (
    <Typography.Text type="secondary" style={{ fontSize: 12, whiteSpace: "nowrap" }}>
      {total}/20
    </Typography.Text>
  ) : null;
  const tagOf = (code: string) => (
    <Tag key={code} color={CHECKLIST_COLOR[code]} style={{ marginInlineEnd: 0 }}>
      <DictText type="comm_checklist" value={code} />
    </Tag>
  );

  if (list.length === 0) {
    const hasChecklist = (row.checklist?.length ?? 0) > 0;
    return (
      <Space size={6} wrap onClick={(e) => e.stopPropagation()}>
        {hasChecklist ? (
          <Typography.Text type="secondary">本轮无新增</Typography.Text>
        ) : (
          <EllipText text={row.content || "-"} />
        )}
        {progress}
      </Space>
    );
  }

  return (
    <Space size={[4, 4]} wrap onClick={(e) => e.stopPropagation()}>
      {list.map(tagOf)}
      {progress}
    </Space>
  );
}

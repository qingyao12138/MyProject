/** R13 通用筛选（飞书式）：筛选按钮 + 条件面板（字段/操作符/值），多条件 AND，
 * 全列表页共享；条件序列化为 JSON [[field,op,value],...] 传后端 filters 参数。
 *
 * R16-10 改版：① 面板打开即自动带一行待输入条件（不用先点「添加条件」）；
 * ② 视觉重做——标题条 + 说明、条件行卡片化、行间「且」连接、删除改图标、底部整宽添加按钮。
 *
 * R16-11：面板内编辑改为**草稿态**，只有点「确定」才真正下发筛选（回车也可确定）——
 * 避免改一个字段、敲一个字就立刻查询，列表一直闪。取消/点面板外关闭 = 丢弃草稿。 */

import { useState, type CSSProperties } from "react";
import { Badge, Button, DatePicker, Input, InputNumber, Modal, Popover, Select, Space, Tag, Typography } from "antd";
import { CheckOutlined, CloseOutlined, FilterOutlined, PlusOutlined } from "@ant-design/icons";
import dayjs from "dayjs";
import { useIsMobile } from "../hooks/useIsMobile";

export type FilterField = {
  key: string;
  label: string;
  type?: "text" | "number" | "date" | "select";
  options?: { value: string | number; label: string }[];
};
export type FilterCond = [string, string, string];

const OPS_BY_TYPE: Record<string, { value: string; label: string }[]> = {
  text: [
    { value: "contains", label: "包含" },
    { value: "eq", label: "等于" },
    { value: "ne", label: "不等于" },
    { value: "empty", label: "为空" },
    { value: "notempty", label: "不为空" },
  ],
  number: [
    { value: "eq", label: "等于" },
    { value: "ne", label: "不等于" },
    { value: "gt", label: "大于" },
    { value: "lt", label: "小于" },
  ],
  date: [
    { value: "eq", label: "等于" },
    { value: "gt", label: "晚于" },
    { value: "lt", label: "早于" },
    { value: "empty", label: "为空" },
  ],
  select: [
    { value: "contains", label: "包含" },
    { value: "eq", label: "等于" },
    { value: "ne", label: "不等于" },
    { value: "empty", label: "为空" },
    { value: "notempty", label: "不为空" },
  ],
};

const NO_VALUE_OPS = new Set(["empty", "notempty"]);
const EMPTY_ROW: FilterCond = ["", "", ""];
const isBlank = (c: FilterCond) => !c[0] && !c[1] && !c[2];
const cloneConds = (cs: FilterCond[]) => cs.map((c) => [...c] as FilterCond);
const condKey = (cs: FilterCond[]) => JSON.stringify(cs);

// 条件行卡片：浅灰底 + 细边 + 圆角，和多条件列表视觉分层
const ROW_CARD: CSSProperties = {
  background: "#f7f8fa",
  border: "1px solid #e8ecf1",
  borderRadius: 8,
  padding: "6px 8px",
  transition: "border-color .15s, background .15s",
};

/** 选完字段后把光标送进「值」输入框，打开面板后可直接连打不用再点一次。
 *  延时 160ms：等 antd 把焦点从下拉收回、行内控件重渲染完再抢焦点。 */
const focusValueOfRow = (i: number, type?: string) => {
  if (type === "select") return; // 下拉类值需要点开选项，抢焦点反而干扰
  const sel = type === "date" ? ".ant-picker input" : type === "number" ? ".ant-input-number input" : ".ant-input";
  window.setTimeout(() => {
    const row = document.querySelector(`.filter-row[data-idx="${i}"]`);
    (row?.querySelector(sel) as HTMLInputElement | null)?.focus();
  }, 160);
};

export function FilterBar(props: {
  fields: FilterField[];
  value: FilterCond[];
  onChange: (conds: FilterCond[]) => void;
}) {
  const [open, setOpen] = useState(false);
  // 草稿：面板内所有编辑都落在 draft 上，点「确定」才提交给父级（父级才去查接口）
  const [draft, setDraft] = useState<FilterCond[]>(props.value);
  const isMobile = useIsMobile();
  const applied = props.value;
  const activeCount = applied.filter((c) => c[0] && c[1]).length;
  const dirty = condKey(draft.filter((c) => !isBlank(c))) !== condKey(applied.filter((c) => !isBlank(c)));
  const hasDraft = draft.some((c) => !isBlank(c));

  // 打开面板：以当前已生效条件为草稿起点；一条都没有就带一行待输入
  const openPanel = () => {
    setDraft(applied.length ? cloneConds(applied) : [EMPTY_ROW]);
    setOpen(true);
  };

  const handleOpenChange = (v: boolean) => {
    if (v) openPanel();
    else setOpen(false);
  };

  // 确定：剔除全空行后下发，面板收起；未点确定的编辑一律丢弃
  const apply = () => {
    const kept = draft.filter((c) => !isBlank(c));
    if (condKey(kept) !== condKey(applied)) props.onChange(kept);
    setOpen(false);
  };

  const cancel = () => setOpen(false);

  const update = (i: number, part: Partial<FilterCond>) => {
    setDraft((cur) =>
      cur.map((c, idx) => (idx === i ? ([part[0] ?? c[0], part[1] ?? c[1], part[2] ?? c[2]] as FilterCond) : c)),
    );
  };

  // 删除：删掉后若一条不剩，回到一行空条件，面板始终「随时可输入」
  const removeAt = (i: number) => {
    setDraft((cur) => {
      const next = cur.filter((_, idx) => idx !== i);
      return next.length ? next : [EMPTY_ROW];
    });
  };

  const fieldOf = (key: string) => props.fields.find((f) => f.key === key);
  const opsOf = (key: string) => OPS_BY_TYPE[fieldOf(key)?.type || "text"];

  const renderValueInput = (i: number) => {
    const [k, op, v] = draft[i];
    if (NO_VALUE_OPS.has(op)) return <Typography.Text type="secondary" style={{ fontSize: 12 }}>—</Typography.Text>;
    const f = fieldOf(k);
    // 手机端弹层整行可用，值输入占满一行；桌面自适应剩余宽度
    const sizing: CSSProperties = isMobile
      ? { width: "100%" }
      : { flex: "1 1 140px", minWidth: 120 };
    if (f?.type === "number") return <InputNumber size="small" placeholder="输入数值" style={sizing} value={v ? Number(v) : undefined} onChange={(x) => update(i, { 2: x == null ? "" : String(x) } as never)} onPressEnter={apply} />;
    if (f?.type === "date") return <DatePicker size="small" placeholder="选择日期" style={sizing} value={v ? dayjs(v) : null} onChange={(d) => update(i, { 2: d ? d.format("YYYY-MM-DD") : "" } as never)} />;
    if (f?.type === "select") return <Select size="small" showSearch optionFilterProp="label" allowClear placeholder="选择值" style={sizing} options={f.options || []} value={v || undefined} onChange={(x) => update(i, { 2: x ?? "" } as never)} />;
    return <Input size="small" placeholder="输入关键词，回车确定" style={sizing} value={v} onChange={(e) => update(i, { 2: e.target.value } as never)} onPressEnter={apply} />;
  };

  const panel = (
    <div style={isMobile ? { width: "100%", boxSizing: "border-box" } : { width: "min(520px, calc(100vw - 48px))", boxSizing: "border-box" }}>
      {/* 标题条 */}
      <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: 8 }}>
        <Space size={6} align="center">
          <span style={{ display: "inline-block", width: 3, height: 14, borderRadius: 2, background: "#1677ff" }} />
          <Typography.Text strong style={{ fontSize: 13 }}>筛选条件</Typography.Text>
          {activeCount > 0 && (
            <Tag color="blue" style={{ marginInlineEnd: 0, fontSize: 11, lineHeight: "16px", padding: "0 6px" }}>{activeCount} 条生效</Tag>
          )}
          {dirty && (
            <Tag color="orange" style={{ marginInlineEnd: 0, fontSize: 11, lineHeight: "16px", padding: "0 6px" }}>未应用</Tag>
          )}
        </Space>
        <Button
          type="link" size="small"
          style={{ fontSize: 12, padding: 0, height: "auto", visibility: hasDraft || activeCount > 0 ? "visible" : "hidden" }}
          onClick={() => setDraft([EMPTY_ROW])}
        >
          清空
        </Button>
      </div>
      <div style={{ fontSize: 12, color: "#8c8c8c", marginTop: 2 }}>满足全部条件；与顶部搜索、字典筛选叠加生效，改完点「确定」才会应用</div>

      {/* 条件列表 */}
      <div
        style={{
          display: "flex", flexDirection: "column", gap: 8, marginTop: 10,
          ...(isMobile ? {} : { maxHeight: 320, overflow: "auto" }),
        }}
      >
        {draft.length === 0 && (
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>点击下方「添加条件」开始筛选</Typography.Text>
        )}
        {draft.map((c, i) => {
          const fieldSelect = (
            <Select
              size="small" showSearch optionFilterProp="label"
              style={isMobile ? { flex: "1 1 118px" } : { width: 130 }}
              placeholder="选择字段"
              value={c[0] || undefined}
              options={props.fields.map((f) => ({ value: f.key, label: f.label }))}
              onChange={(k) => { update(i, { 0: k, 1: "", 2: "" } as never); focusValueOfRow(i, fieldOf(k)?.type); }}
            />
          );
          const opSelect = (
            <Select
              size="small" style={{ width: 86, flex: isMobile ? "0 0 86px" : undefined }}
              placeholder="条件" value={c[1] || undefined}
              options={c[0] ? opsOf(c[0]) : OPS_BY_TYPE.text}
              onChange={(op) => update(i, { 1: op, 2: NO_VALUE_OPS.has(op) ? "" : c[2] } as never)}
            />
          );
          const delBtn = (
            <Button
              size="small" type="text" title="删除该条件"
              icon={<CloseOutlined style={{ fontSize: 11 }} />}
              style={{ flex: "0 0 auto", color: "#98a0ad", width: 24, minWidth: 24, padding: 0 }}
              onClick={() => removeAt(i)}
            />
          );

          return (
            <div key={i} className="filter-row" data-idx={i}>
              {i > 0 && (
                <div style={{ margin: "0 0 6px 2px" }}>
                  <span style={{
                    display: "inline-block", fontSize: 11, lineHeight: "16px",
                    padding: "0 6px", borderRadius: 4, background: "#f0f2f5", color: "#8c8c8c",
                  }}>
                    且
                  </span>
                </div>
              )}
              {isMobile ? (
                <div style={ROW_CARD} className="filter-card">
                  <div style={{ display: "flex", gap: 6, alignItems: "center" }}>
                    {fieldSelect}
                    {opSelect}
                    {delBtn}
                  </div>
                  <div style={{ marginTop: 6 }}>{renderValueInput(i)}</div>
                </div>
              ) : (
                <div style={{ ...ROW_CARD, display: "flex", flexWrap: "wrap", gap: 6, alignItems: "center" }} className="filter-card">
                  {fieldSelect}
                  {opSelect}
                  {renderValueInput(i)}
                  {delBtn}
                </div>
              )}
            </div>
          );
        })}
      </div>

      <Button
        size="small" type="dashed" block icon={<PlusOutlined />}
        style={{ marginTop: 10, height: 32 }}
        onClick={() => setDraft((cur) => [...cur, EMPTY_ROW])}
      >
        添加条件
      </Button>

      {/* 确认区：只有这里点「确定」才真正下发筛选 */}
      <div style={{ display: "flex", alignItems: "center", gap: 8, marginTop: 10, paddingTop: 10, borderTop: "1px solid #f0f2f5" }}>
        <Typography.Text type="secondary" style={{ fontSize: 11 }}>
          {dirty ? "有改动待应用" : "回车或点确定应用"}
        </Typography.Text>
        <div style={{ flex: 1 }} />
        <Button size="small" onClick={cancel}>取消</Button>
        <Button size="small" type="primary" icon={<CheckOutlined />} onClick={apply}>确定</Button>
      </div>
    </div>
  );

  const trigger = (
    <Badge count={activeCount} size="small" offset={[-2, 2]}>
      <Button size="small" icon={<FilterOutlined />} onClick={isMobile ? openPanel : undefined}>筛选</Button>
    </Badge>
  );

  // 手机端：居中弹窗（宽度随屏幕收窄），避免 Popover 右对齐后向左溢出屏幕
  if (isMobile) {
    return (
      <>
        {trigger}
        <Modal
          title="筛选"
          open={open}
          onCancel={cancel}
          centered
          width="calc(100vw - 24px)"
          styles={{ body: { padding: 12, maxHeight: "62vh", overflow: "auto" } }}
          footer={null}
        >
          {panel}
        </Modal>
      </>
    );
  }

  return (
    <Popover
      trigger="click" placement="bottomRight" open={open} onOpenChange={handleOpenChange}
      overlayStyle={{ maxWidth: "calc(100vw - 16px)" }}
      getPopupContainer={() => document.body}
      content={panel}
    >
      {trigger}
    </Popover>
  );
}

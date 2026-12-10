/** 自动化管理（admin）：规则卡片（开关）+ 执行记录。R14 定稿：仅保留两条内置规则，自定义建造器已按需求移除。 */

import { useEffect, useState } from "react";
import {
  Button, Card, message, Space, Switch, Table, Tabs, Tag, Typography,
} from "antd";
import { client, errMsg, type Page } from "../api/client";
import type { AutomationRule, AutomationRun } from "../api/types";

export default function Automation() {
  return (
    <div className="page">
      <Typography.Title level={4}>自动化</Typography.Title>
      <Typography.Paragraph type="secondary" style={{ marginTop: -4, marginBottom: 8 }}>
        系统会在「某件事发生时自动替你做事」——目前负责盯两件事：客户一周没跟进就提醒、权限被调整时告知本人。
        不需要提醒的时候可以用开关临时关掉。
      </Typography.Paragraph>
      <Tabs
        items={[
          { key: "rules", label: "规则", children: <RulesPanel /> },
          { key: "runs", label: "执行记录", children: <RunsPanel /> },
        ]}
      />
    </div>
  );
}

/** 从动作配置提取通知对象（notify 动作的 to 字段），给用户看人话版 */
function notifyTargets(action: unknown): string | null {
  const arr = Array.isArray(action) ? (action as { type?: string; to?: unknown }[]) : [];
  const tos = arr.filter((a) => a?.type === "notify").flatMap((a) => (Array.isArray(a.to) ? a.to : [a.to]));
  if (!tos.length) return null;
  const label = (t: unknown) =>
    t === "owner" ? "单据负责人（归属销售）"
    : t === "collaborators" ? "协同人"
    : t === "manager" ? "归属销售的分管主管"
    : t === "self" ? "当事用户本人"
    : String(t ?? "");
  return [...new Set(tos.map(label))].filter(Boolean).join("、");
}

function RulesPanel() {
  const [rules, setRules] = useState<AutomationRule[]>([]);

  const load = () => {
    client
      .get<AutomationRule[]>("/automation/rules")
      .then((r) => setRules(r.data))
      .catch((e) => message.error(errMsg(e)));
  };

  useEffect(load, []);

  const toggle = async (rule: AutomationRule, active: boolean) => {
    try {
      await client.patch(`/automation/rules/${rule.id}/toggle`, null, { params: { is_active: active } });
      message.success(active ? "已启用" : "已停用");
      load();
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  return (
    <Space direction="vertical" size="middle" style={{ width: "100%" }}>
      {rules.map((r) => (
        <Card
          key={r.id}
          size="small"
          title={
            <Space>
              {r.name}
              {!r.is_active && <Tag color="default">已停用</Tag>}
            </Space>
          }
          extra={<Switch checked={r.is_active} onChange={(v) => void toggle(r, v)} />}
        >
          <div>触发：{r.trigger_summary}</div>
          <div>动作：{r.action_summary}</div>
          {notifyTargets(r.action) && (
            <div>
              <Typography.Text type="secondary">📢 通知对象：</Typography.Text>
              <Typography.Text strong>{notifyTargets(r.action)}</Typography.Text>
            </div>
          )}
          {r.remark && <div style={{ color: "#888" }}>{r.remark}</div>}
        </Card>
      ))}
    </Space>
  );
}

/** 执行记录的表名 → 中文 */
const RUN_TABLE_CN: Record<string, string> = {
  crm_orders: "订单", crm_deliveries: "交付", crm_opportunities: "商机", crm_activities: "跟进",
  crm_leads: "线索", crm_customers: "客户", sys_user_permissions: "用户权限",
};

const STATUS_CN: Record<string, { label: string; color: string }> = {
  success: { label: "成功", color: "green" },
  failed: { label: "失败", color: "red" },
  skipped: { label: "未执行", color: "default" },
};

const SKIP_CN: Record<string, string> = {
  "条件不匹配": "当时的情况不符合规则条件",
  "幂等命中": "之前已经提醒过，没有重复发",
};

/** 执行结果 JSON → 人话 */
function runResultText(v: Record<string, unknown> | null): string {
  if (!v) return "-";
  if (typeof v.error === "string") return `出错了：${v.error.slice(0, 60)}`;
  if (typeof v.reason === "string") return SKIP_CN[v.reason] ?? v.reason;
  const parts: string[] = [];
  const notes = v.notifications as { to?: unknown[] }[] | undefined;
  if (Array.isArray(notes) && notes.length) parts.push(`发出 ${notes.length} 条通知`);
  const created = (v.created ?? {}) as Record<string, unknown>;
  for (const [table, rec] of Object.entries(created)) {
    if (rec && typeof rec === "object") parts.push(`自动创建了${RUN_TABLE_CN[table] ?? table}记录`);
  }
  return parts.join("，") || "-";
}

function RunsPanel() {
  const [data, setData] = useState<Page<AutomationRun>>({ items: [], total: 0, page: 1, page_size: 20 });
  const [status, setStatus] = useState<string | undefined>(undefined);
  const [ruleNames, setRuleNames] = useState<Record<number, string>>({});

  const load = (page = 1) => {
    client
      .get<Page<AutomationRun>>("/automation/runs", { params: { page, page_size: 20, status } })
      .then((r) => setData(r.data))
      .catch((e) => message.error(errMsg(e)));
  };

  useEffect(() => {
    load(1);
    client
      .get<AutomationRule[]>("/automation/rules")
      .then((r) => setRuleNames(Object.fromEntries((Array.isArray(r.data) ? r.data : []).map((x) => [x.id, x.name]))))
      .catch(() => undefined);
  }, [status]);

  return (
    <>
      <Space style={{ marginBottom: 12 }}>
        <Button size="small" type={status ? "default" : "primary"} onClick={() => setStatus(undefined)}>全部</Button>
        <Button size="small" type={status === "success" ? "primary" : "default"} onClick={() => setStatus("success")}>成功</Button>
        <Button size="small" type={status === "failed" ? "primary" : "default"} onClick={() => setStatus("failed")}>失败</Button>
        <Button size="small" type={status === "skipped" ? "primary" : "default"} onClick={() => setStatus("skipped")}>未执行</Button>
      </Space>
      <Table
        rowKey="id" dataSource={data.items}
        pagination={{
          current: data.page, pageSize: data.page_size, total: data.total,
          onChange: (p) => load(p), showSizeChanger: false,
        }}
        columns={[
          { title: "时间", dataIndex: "created_at", width: 150, render: (v: string) => v?.slice(0, 19).replace("T", " ") },
          { title: "规则", dataIndex: "rule_id", width: 160, render: (v: number) => ruleNames[v] ?? `规则#${v}` },
          {
            title: "涉及的单据", width: 140,
            render: (_: unknown, r: AutomationRun) => `${RUN_TABLE_CN[r.trigger_table] ?? r.trigger_table}（编号 ${r.trigger_record_id}）`,
          },
          {
            title: "结果", dataIndex: "status", width: 90,
            render: (v: string) => {
              const s = STATUS_CN[v] ?? { label: v, color: "default" };
              return <Tag color={s.color}>{s.label}</Tag>;
            },
          },
          {
            title: "具体做了什么", dataIndex: "result",
            render: (v: Record<string, unknown> | null) => (
              <span style={{ fontSize: 12 }}>{runResultText(v)}</span>
            ),
          },
        ]}
      />
    </>
  );
}

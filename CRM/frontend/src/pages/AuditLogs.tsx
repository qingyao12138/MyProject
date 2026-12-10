/** 审计日志（P4 验收 4）：关键变更的操作人与前后值。 */

import { useEffect, useState } from "react";
import { message, Select, Space, Table, Tag, Typography } from "antd";
import { client, errMsg, type Page } from "../api/client";

interface AuditItem {
  id: number;
  table_name: string;
  record_id: number;
  action: string;
  changed: Record<string, { old: unknown; new: unknown }> | null;
  operator_id: number;
  operator_name: string;
  created_at: string;
}

const TABLE_LABEL: Record<string, string> = {
  crm_orders: "订单", crm_customers: "客户", crm_deliveries: "交付",
  crm_opportunities: "机会", crm_leads: "线索",
};
const ACTION_LABEL: Record<string, string> = {
  create: "创建", update: "更新", state_change: "状态变更", assign: "归属变更", delete: "删除",
};

export default function AuditLogs() {
  const [data, setData] = useState<Page<AuditItem>>({ items: [], total: 0, page: 1, page_size: 20 });
  const [tableName, setTableName] = useState<string | undefined>(undefined);
  const [action, setAction] = useState<string | undefined>(undefined);

  const load = (page = 1) => {
    client
      .get<Page<AuditItem>>("/audit-logs", { params: { page, page_size: 20, table_name: tableName, action } })
      .then((r) => setData(r.data))
      .catch((e) => message.error(errMsg(e)));
  };

  useEffect(() => {
    load(1);
  }, [tableName, action]);

  return (
    <div className="page">
      <Typography.Title level={4}>审计日志</Typography.Title>
      <Space style={{ marginBottom: 12 }} wrap>
        <Select
          allowClear placeholder="业务对象" style={{ width: 130 }}
          options={Object.entries(TABLE_LABEL).map(([value, label]) => ({ value, label }))}
          onChange={(v) => setTableName(v)}
        />
        <Select
          allowClear placeholder="动作" style={{ width: 120 }}
          options={Object.entries(ACTION_LABEL).map(([value, label]) => ({ value, label }))}
          onChange={(v) => setAction(v)}
        />
      </Space>
      <Table
        rowKey="id"
        dataSource={data.items}
          scroll={{ x: 1600 }}
        pagination={{
          current: data.page, pageSize: data.page_size, total: data.total,
          onChange: (p) => load(p), showSizeChanger: false,
        }}
        columns={[
          {
            title: "时间", fixed: "left" as const, dataIndex: "created_at", width: 160,
            render: (v: string) => v?.slice(0, 19).replace("T", " "),
          },
          {
            title: "对象", width: 140,
            render: (_: unknown, r: AuditItem) => `${TABLE_LABEL[r.table_name] || r.table_name}#${r.record_id}`,
          },
          {
            title: "动作", dataIndex: "action", width: 100,
            render: (v: string) => <Tag>{ACTION_LABEL[v] || v}</Tag>,
          },
          { title: "操作人", dataIndex: "operator_name", width: 100 },
          {
            title: "变更内容",
            dataIndex: "changed",
            render: (changed: AuditItem["changed"]) =>
              changed ? (
                <Space direction="vertical" size={0}>
                  {Object.entries(changed).map(([field, diff]) => (
                    <span key={field} style={{ fontSize: 12 }}>
                      {field}: <Tag>{String(diff.old ?? "∅")}</Tag> → <Tag color="green">{String(diff.new ?? "∅")}</Tag>
                    </span>
                  ))}
                </Space>
              ) : (
                "-"
              ),
          },
        ]}
      />
    </div>
  );
}

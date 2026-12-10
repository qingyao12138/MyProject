/** R12 InfoTable：详情信息的 Excel 式表格展示（替代 Descriptions 键值对）。
 * bordered 两列（项目/内容），行高一致、无边距挤压，与列表页风格统一。
 */
import { Table } from "antd";
import type { ReactNode } from "react";

export function InfoTable({ rows, title }: { rows: [string, ReactNode][]; title?: string }) {
  return (
    <Table
      size="small"
      bordered
      pagination={false}
      showHeader
      title={title ? () => <span style={{ fontWeight: 600 }}>{title}</span> : undefined}
      columns={[
        { title: "项目", dataIndex: "field", width: 130, onCell: () => ({ style: { background: "#fafafa", fontWeight: 500, whiteSpace: "nowrap" } }) },
        { title: "内容", dataIndex: "value" },
      ]}
      dataSource={rows.map(([field, value], i) => ({ key: i, field, value }))}
      scroll={{ x: true }}
    />
  );
}

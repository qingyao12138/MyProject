/** 编号规则设置（04 §2.10，admin）。保存前预览示例号。 */

import { useEffect, useState } from "react";
import {
  Button, Card, Form, Input, InputNumber, message, Select, Space, Switch, Typography,
} from "antd";
import { client, errMsg } from "../api/client";
import type { DocNumberRule } from "../api/types";

const DOCS = [
  { doc_type: "order", label: "订单" },
  { doc_type: "delivery", label: "交付" },
];

export default function SettingsNumbering() {
  return (
    <div className="page">
      <Typography.Title level={4}>编号规则</Typography.Title>
      <Space direction="vertical" size="large" style={{ width: "100%" }}>
        {DOCS.map((d) => <RuleCard key={d.doc_type} docType={d.doc_type} label={d.label} />)}
      </Space>
    </div>
  );
}

function RuleCard({ docType, label }: { docType: string; label: string }) {
  const [rule, setRule] = useState<DocNumberRule | null>(null);
  const [form] = Form.useForm();

  const load = () => {
    client
      .get<DocNumberRule>(`/doc-number-rules/${docType}`)
      .then((r) => {
        setRule(r.data);
        form.setFieldsValue(r.data);
      })
      .catch((e) => message.error(errMsg(e)));
  };

  useEffect(load, [docType, form]);

  return (
    <Card
      title={`${label}（${docType}）`}
      extra={rule?.sample && <Typography.Text type="success">下一个编号将形如 {rule.sample}</Typography.Text>}
    >
      <Form
        form={form} layout="inline" style={{ flexWrap: "wrap", rowGap: 12 }}
        onFinish={async (values) => {
          try {
            const { data } = await client.put<DocNumberRule>(`/doc-number-rules/${docType}`, values);
            setRule(data);
            message.success(`${label}编号规则已更新`);
          } catch (e) {
            message.error(errMsg(e));
          }
        }}
      >
        <Form.Item name="prefix" label="前缀" rules={[{ required: true }]}>
          <Input style={{ width: 90 }} maxLength={10} />
        </Form.Item>
        <Form.Item name="date_format" label="日期格式">
          <Select
            style={{ width: 110 }}
            options={[
              { value: "%Y%m%d", label: "YYYYMMDD（日）" },
              { value: "%Y%m", label: "YYYYMM（月）" },
              { value: "%Y", label: "YYYY（年）" },
            ]}
          />
        </Form.Item>
        <Form.Item name="reset_rule" label="重置规则">
          <Select
            style={{ width: 100 }}
            options={[
              { value: "none", label: "不重置" },
              { value: "year", label: "按年" },
              { value: "month", label: "按月" },
              { value: "day", label: "按日" },
            ]}
          />
        </Form.Item>
        <Form.Item name="seq_start" label="起始值">
          <InputNumber min={1} style={{ width: 80 }} />
        </Form.Item>
        <Form.Item name="enabled" label="启用" valuePropName="checked">
          <Switch />
        </Form.Item>
        <Button type="primary" htmlType="submit">保存</Button>
      </Form>
      {rule && (
        <Typography.Text type="secondary" style={{ display: "block", marginTop: 8 }}>
          当前流水号：{rule.current_seq}（改重置规则后，下一周期自动归 {rule.seq_start}）
        </Typography.Text>
      )}
    </Card>
  );
}

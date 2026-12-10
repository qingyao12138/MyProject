/** 字典管理（04 §2.10，admin）：左类型右选项双栏。 */

import { useEffect, useState } from "react";
import {
  Button, Col, Form, Input, InputNumber, message, Modal, Row, Switch, Table, Typography,
} from "antd";
import { client, errMsg } from "../api/client";

interface DictRow {
  id: number;
  dict_type: string;
  value: string;
  label: string;
  sort: number;
  is_active: boolean;
}

const TYPE_LABELS: Record<string, string> = {
  lead_source: "线索来源",
  customer_source: "客户来源",
  industry: "行业",
  customer_profile: "客户画像标签",
  contact_role: "联系人角色",
  contact_title: "联系人职务",
  contact_dept: "联系人部门",
  contact_profile: "联系人画像标签",
  touch_method: "触达方式",
  comm_checklist: "沟通话题清单",
  rating_grade: "评级档位",
  opp_stage: "销售阶段",
  action_type: "动作类型",
  delivery_stage: "交付阶段",
};

/** 左侧列表按业务流程排序（线索→客户→联系人→跟进→商机→订单→交付），未知类型排最后 */
const TYPE_ORDER = Object.keys(TYPE_LABELS);

export default function SettingsDicts() {
  const [rows, setRows] = useState<DictRow[]>([]);
  const [dictType, setDictType] = useState<string>("lead_source");
  const [addOpen, setAddOpen] = useState(false);
  const [form] = Form.useForm();

  const load = () => {
    client
      .get<DictRow[]>("/dicts/all")
      .then((r) => setRows(r.data))
      .catch((e) => message.error(errMsg(e)));
  };

  useEffect(load, []);

  const types = [...new Set(rows.map((r) => r.dict_type))].sort(
    (a, b) => {
      const ia = TYPE_ORDER.indexOf(a), ib = TYPE_ORDER.indexOf(b);
      return (ia === -1 ? 999 : ia) - (ib === -1 ? 999 : ib) || a.localeCompare(b);
    },
  );
  const filtered = rows.filter((r) => r.dict_type === dictType);

  return (
    <div className="page">
      <Typography.Title level={4}>字典管理</Typography.Title>
      <Row gutter={16}>
        <Col xs={24} md={6}>
          <Table
            rowKey="dict_type" size="small" pagination={false}
            dataSource={types.map((t) => ({ dict_type: t }))}
            columns={[{
              title: "字典类型",
              dataIndex: "dict_type",
              render: (v: string) => (
                <a
                  style={{ fontWeight: v === dictType ? 600 : 400 }}
                  onClick={() => setDictType(v)}
                >
                  {TYPE_LABELS[v] || v}
                </a>
              ),
            }]}
          />
        </Col>
        <Col xs={24} md={18}>
          <div style={{ marginBottom: 8, display: "flex", justifyContent: "space-between" }}>
            <Typography.Text strong>{TYPE_LABELS[dictType] || dictType}</Typography.Text>
            <Button size="small" type="primary" onClick={() => setAddOpen(true)}>新增选项</Button>
          </div>
          <Table
            rowKey="id" size="small" pagination={false}
            dataSource={filtered}
          scroll={{ x: 1000 }}
            columns={[
              { title: "存储值", dataIndex: "value" },
              { title: "显示值", dataIndex: "label" },
              { title: "排序", dataIndex: "sort" },
              {
                title: "启用", dataIndex: "is_active",
                render: (v: boolean) => <Switch size="small" checked={v} disabled />,
              },
              {
                // 黑盒 DICT-01：提供删除入口，清理测试残留（如 bb_test）
                title: "操作",
                render: (_: unknown, r: DictRow) => (
                  <Button
                    size="small" danger
                    onClick={() =>
                      Modal.confirm({
                        title: "删除字典选项",
                        content: `确认删除「${TYPE_LABELS[r.dict_type] || r.dict_type} / ${r.label}」？已引用该值的历史数据不受影响，但新增时不可再选。`,
                        okText: "删除",
                        okButtonProps: { danger: true },
                        onOk: async () => {
                          try {
                            await client.delete(`/dicts/${r.id}`);
                            message.success("已删除");
                            load();
                          } catch (e) {
                            message.error(errMsg(e));
                          }
                        },
                      })
                    }
                  >
                    删除
                  </Button>
                ),
              },
            ]}
          />
        </Col>
      </Row>
      <Modal
        title={`新增选项（${TYPE_LABELS[dictType] || dictType}）`}
        open={addOpen}
        onCancel={() => setAddOpen(false)}
        onOk={async () => {
          const values = await form.validateFields();
          try {
            await client.post("/dicts", { ...values, dict_type: dictType });
            message.success("已新增");
            setAddOpen(false);
            form.resetFields();
            load();
          } catch (e) {
            message.error(errMsg(e));
          }
        }}
      >
        <Form form={form} layout="vertical">
          <Form.Item
            name="value" label="存储值（英文码）"
            rules={[
              { required: true, message: "请填写存储值" },
              { pattern: /^[a-z][a-z0-9_]*$/, message: "英文码须为小写字母开头的字母/数字/下划线" },
            ]}
          >
            <Input placeholder="如 wechat" />
          </Form.Item>
          <Form.Item name="label" label="显示值（中文）" rules={[{ required: true }]}>
            <Input />
          </Form.Item>
          <Form.Item name="sort" label="排序" initialValue={0}>
            <InputNumber />
          </Form.Item>
        </Form>
      </Modal>
    </div>
  );
}

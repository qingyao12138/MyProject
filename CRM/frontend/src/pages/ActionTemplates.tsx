/** 动作模板（04 §2.10，P4）：卡片流 + 编辑抽屉。 */

import { useEffect, useState } from "react";
import { Button, Card, Drawer, Empty, Form, Input, message, Select, Space, Tag, Typography } from "antd";
import { client, errMsg } from "../api/client";
import { usePerms } from "../hooks/usePerms";

interface Template {
  id: number;
  name: string;
  atype: string | null;
  applicable_stage: string | null;
  content_template: string;
  channels: string[] | null;
  trigger_cond: string | null;
  use_count: number;
  is_active: boolean;
}

const CHANNEL_LABEL: Record<string, string> = {
  phone: "电话", wechat: "微信", sms: "短信", email: "邮件", visit: "上门", meeting: "会面",
};
const STAGE_LABEL: Record<string, string> = {
  initial_visit: "初访", proposal: "方案", quote: "报价", negotiation: "谈判",
};

export default function ActionTemplates() {
  const [templates, setTemplates] = useState<Template[]>([]);
  const [editing, setEditing] = useState<Template | null>(null);
  const [open, setOpen] = useState(false);
  const me = JSON.parse(localStorage.getItem("crm_user") || "{}");
  // R15：按权限点判断（不再按角色字符串，自定义角色被授予 automation.manage 同样可写）
  const { scopeOf } = usePerms(me.permissions, me.role, me.id);
  const canWrite = scopeOf("automation.manage") !== "none";

  const load = () => {
    client
      .get<Template[]>("/action-templates")
      .then((r) => setTemplates(r.data))
      .catch((e) => message.error(errMsg(e)));
  };

  useEffect(load, []);

  return (
    <div className="page">
      <div className="page-header">
        <Typography.Title level={4}>动作模板</Typography.Title>
        {canWrite && (
          <Button type="primary" onClick={() => { setEditing(null); setOpen(true); }}>
            新建模板
          </Button>
        )}
      </div>
      {templates.length === 0 && (
        <Empty description="暂无动作模板">
          {canWrite && (
            <Button type="primary" onClick={() => { setEditing(null); setOpen(true); }}>
              新建第一个模板
            </Button>
          )}
        </Empty>
      )}
      <div style={{ display: "grid", gap: 12, gridTemplateColumns: "repeat(auto-fill, minmax(280px, 1fr))" }}>
        {templates.map((t) => (
          <Card
            key={t.id}
            size="small"
            title={t.name}
            extra={<Tag>{t.use_count} 次</Tag>}
            hoverable={canWrite}
            onClick={canWrite ? () => { setEditing(t); setOpen(true); } : undefined}
          >
            <Space wrap size={4} style={{ marginBottom: 8 }}>
              {t.atype && <Tag color="blue">{t.atype}</Tag>}
              {t.applicable_stage && (
                <Tag color="cyan">{STAGE_LABEL[t.applicable_stage] || t.applicable_stage}</Tag>
              )}
              {(t.channels || []).map((c) => (
                <Tag key={c}>{CHANNEL_LABEL[c] || c}</Tag>
              ))}
              {!t.is_active && <Tag color="default">已停用</Tag>}
            </Space>
            <div style={{ color: "#666", fontSize: 13, whiteSpace: "pre-wrap" }}>
              {t.content_template.slice(0, 100)}
            </div>
          </Card>
        ))}
      </div>
      <TemplateDrawer
        open={open}
        editing={editing}
        onClose={() => setOpen(false)}
        onDone={() => { setOpen(false); load(); }}
      />
    </div>
  );
}

function TemplateDrawer(props: {
  open: boolean; editing: Template | null; onClose: () => void; onDone: () => void;
}) {
  const [form] = Form.useForm();
  useEffect(() => {
    if (props.open) {
      // R16 缺陷修复：新建先清空，避免上次编辑的模板内容残留
      form.resetFields();
      form.setFieldsValue(props.editing || { channels: ["phone"] });
    }
  }, [props.open, props.editing, form]);

  return (
    <Drawer
      title={props.editing ? "编辑模板" : "新建模板"}
      open={props.open}
      onClose={props.onClose}
      width="min(460px, 100%)"
    >
      <Form
        form={form}
        layout="vertical"
        onFinish={async (values) => {
          try {
            if (props.editing) {
              await client.patch(`/action-templates/${props.editing.id}`, values);
            } else {
              await client.post("/action-templates", values);
            }
            message.success("已保存");
            props.onDone();
          } catch (e) {
            message.error(errMsg(e));
          }
        }}
      >
        <Form.Item name="name" label="模板名称" rules={[{ required: true }]}><Input /></Form.Item>
        <Form.Item name="atype" label="动作类型">
          <Select
            allowClear
            options={[
              { value: "phone_call", label: "电话" }, { value: "visit", label: "拜访" },
              { value: "gift", label: "礼品" }, { value: "proposal", label: "方案" },
            ]}
          />
        </Form.Item>
        <Form.Item name="applicable_stage" label="适用阶段">
          <Select
            allowClear
            options={Object.entries(STAGE_LABEL).map(([value, label]) => ({ value, label }))}
          />
        </Form.Item>
        <Form.Item name="channels" label="触达渠道">
          <Select
            mode="multiple"
            options={Object.entries(CHANNEL_LABEL).map(([value, label]) => ({ value, label }))}
          />
        </Form.Item>
        <Form.Item name="content_template" label="内容模板" rules={[{ required: true }]}>
          <Input.TextArea rows={5} placeholder="话术/动作内容，跟进时可一键套用" />
        </Form.Item>
        <Form.Item name="trigger_cond" label="使用时机（说明）">
          <Input placeholder="自然语言描述，如：客户初次报价后 3 天" />
        </Form.Item>
        <Button type="primary" htmlType="submit" block>保存</Button>
      </Form>
    </Drawer>
  );
}

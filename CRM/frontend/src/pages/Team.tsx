/** 我的团队（R14）：主管邀请销售入队 / 销售申请离队，对方确认后生效。 */

import { useEffect, useState } from "react";
import {
  Avatar, Button, Card, Empty, Form, Input, List, message, Modal, Popconfirm, Select, Space, Tag, Typography,
} from "antd";
import { CheckOutlined, CloseOutlined, TeamOutlined, UserAddOutlined } from "@ant-design/icons";
import { client, errMsg } from "../api/client";
import { usePerms } from "../hooks/usePerms";
import { useAuth } from "../stores/auth";

interface TeamUser {
  id: number;
  name: string;
  username: string;
  role: string;
  role_name?: string | null;
}

interface TeamRequest {
  id: number;
  kind: "invite" | "leave";
  status: string;
  message: string | null;
  manager: TeamUser | null;
  sales: TeamUser | null;
  created_at: string;
  updated_at: string;
}

interface Overview {
  role: string;
  /** R16：能否带团队 / 能否入队（由角色模板的团队权限决定） */
  can_lead: boolean;
  can_join: boolean;
  manager: TeamUser | null;
  members: TeamUser[];
  incoming: TeamRequest[];
  outgoing: TeamRequest[];
  history: TeamRequest[];
  can_request_leave: boolean;
}

interface Candidate extends TeamUser {
  manager_name: string | null;
  pending_invite_id: number | null;
}

const ROLE_LABEL: Record<string, string> = {
  admin: "管理员", manager: "销售主管", sales: "销售", ops: "交付/运营",
};
const STATUS_TAG: Record<string, { color: string; label: string }> = {
  pending: { color: "processing", label: "待处理" },
  accepted: { color: "success", label: "已同意" },
  declined: { color: "default", label: "已拒绝" },
  cancelled: { color: "default", label: "已撤回" },
};

const fmt = (s: string | null) => (s ? s.slice(0, 16).replace("T", " ") : "");

export default function Team() {
  const currentUser = useAuth((s) => s.user);
  const refreshMe = useAuth((s) => s.refreshMe);
  const role = currentUser?.role || JSON.parse(localStorage.getItem("crm_user") || "{}").role;
  // R16：团队身份改由权限点决定（角色模板可配），接口返回为准，首屏未加载时用登录态权限兜底
  const { hasPerm } = usePerms(
    currentUser?.permissions ?? JSON.parse(localStorage.getItem("crm_user") || "{}").permissions,
    role,
    currentUser?.id,
  );

  const [data, setData] = useState<Overview | null>(null);
  // 主管视角 / 成员视角：接口结果优先（含个人微调后的真实值）
  const isManager = data ? data.can_lead : hasPerm("team.lead");
  const isSales = data ? data.can_join : hasPerm("team.join");
  const [loading, setLoading] = useState(false);
  const [inviteOpen, setInviteOpen] = useState(false);
  const [leaveOpen, setLeaveOpen] = useState(false);
  const [candidates, setCandidates] = useState<Candidate[]>([]);
  const [saving, setSaving] = useState(false);
  const [inviteForm] = Form.useForm();
  const [leaveForm] = Form.useForm();

  const load = async () => {
    setLoading(true);
    try {
      const { data: d } = await client.get<Overview>("/team/overview");
      setData(d);
    } catch (e) {
      message.error(errMsg(e));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => { void load(); }, []);

  /** 处理完申请后：团队关系变了 → 同步刷新登录态（team_members / manager_id 供数据范围使用） */
  const afterChange = async (tip: string) => {
    message.success(tip);
    await Promise.all([load(), refreshMe()]);
    window.dispatchEvent(new Event("crm:team-changed"));
  };

  const doRespond = async (req: TeamRequest, action: "accept" | "decline") => {
    try {
      await client.post(`/team/requests/${req.id}/respond`, { action });
      await afterChange(action === "accept" ? "已同意" : "已拒绝");
    } catch (e) {
      message.error(errMsg(e));
      void load();
    }
  };

  const doCancel = async (req: TeamRequest) => {
    try {
      await client.post(`/team/requests/${req.id}/cancel`);
      await afterChange("已撤回");
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  const openInvite = async () => {
    try {
      const { data: d } = await client.get<{ items: Candidate[] }>("/team/candidates");
      setCandidates(d.items || []);
      inviteForm.resetFields();
      setInviteOpen(true);
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  const submitInvite = async () => {
    const v = await inviteForm.validateFields();
    setSaving(true);
    try {
      await client.post("/team/invites", { sales_id: v.sales_id, message: v.message || null });
      setInviteOpen(false);
      message.success("邀请已发出，等待对方确认");
      void load();
    } catch (e) {
      message.error(errMsg(e));
    } finally {
      setSaving(false);
    }
  };

  const submitLeave = async () => {
    const v = await leaveForm.validateFields();
    setSaving(true);
    try {
      await client.post("/team/leave", { message: v.message || null });
      setLeaveOpen(false);
      message.success("离队申请已提交，等待主管处理");
      void load();
    } catch (e) {
      message.error(errMsg(e));
    } finally {
      setSaving(false);
    }
  };

  const incomingTitle = (r: TeamRequest) =>
    r.kind === "invite"
      ? `${r.manager?.name || "主管"} 邀请你加入团队`
      : `${r.sales?.name || "销售"} 申请离开你的团队`;

  const rowMeta = (r: TeamRequest) => {
    const other = r.kind === "invite" ? r.manager : r.sales;
    return (
      <Space size={8} wrap>
        <Typography.Text strong>{other?.name || "-"}</Typography.Text>
        {other?.username && <Typography.Text type="secondary">（{other.username}）</Typography.Text>}
        <Tag color={r.kind === "invite" ? "blue" : "orange"}>{r.kind === "invite" ? "入队邀请" : "离队申请"}</Tag>
        {r.status !== "pending" && (
          <Tag color={STATUS_TAG[r.status]?.color}>{STATUS_TAG[r.status]?.label || r.status}</Tag>
        )}
        <Typography.Text type="secondary" style={{ fontSize: 12 }}>{fmt(r.created_at)}</Typography.Text>
      </Space>
    );
  };

  return (
    <div className="page">
      <div className="page-header">
        <Typography.Title level={4}>我的团队</Typography.Title>
        <Space wrap>
          {isManager && (
            <Button type="primary" icon={<UserAddOutlined />} onClick={() => void openInvite()}>
              邀请团队成员
            </Button>
          )}
          {isSales && data?.manager && data.can_request_leave && (
            <Button onClick={() => { leaveForm.resetFields(); setLeaveOpen(true); }}>申请离开团队</Button>
          )}
        </Space>
      </div>

      <Space direction="vertical" size={12} style={{ width: "100%" }}>
        {/* 待我处理 */}
        {!!data?.incoming.length && (
          <Card size="small" title={<span>待我处理 <Tag color="red">{data.incoming.length}</Tag></span>}>
            <List
              dataSource={data.incoming}
              renderItem={(r) => (
                <List.Item
                  actions={[
                    <Button
                      key="a" type="primary" size="small" icon={<CheckOutlined />}
                      onClick={() => void doRespond(r, "accept")}
                    >
                      同意
                    </Button>,
                    <Button
                      key="d" size="small" icon={<CloseOutlined />}
                      onClick={() => void doRespond(r, "decline")}
                    >
                      拒绝
                    </Button>,
                  ]}
                >
                  <List.Item.Meta
                    avatar={<Avatar icon={<TeamOutlined />} />}
                    title={<Typography.Text strong>{incomingTitle(r)}</Typography.Text>}
                    description={
                      <Space direction="vertical" size={2}>
                        {r.message && <span>留言：{r.message}</span>}
                        <Typography.Text type="secondary" style={{ fontSize: 12 }}>{fmt(r.created_at)}</Typography.Text>
                      </Space>
                    }
                  />
                </List.Item>
              )}
            />
          </Card>
        )}

        {/* 团队概况 */}
        {isManager ? (
          <Card size="small" title={`团队成员（${data?.members.length ?? 0}）`} loading={loading}>
            {data && data.members.length > 0 ? (
              <List
                dataSource={data.members}
                renderItem={(m) => (
                  <List.Item>
                    <List.Item.Meta
                      avatar={<Avatar>{m.name.slice(0, 1)}</Avatar>}
                      title={<Space size={6}><span>{m.name}</span><Typography.Text type="secondary">（{m.username}）</Typography.Text></Space>}
                      description={m.role_name || ROLE_LABEL[m.role] || m.role}
                    />
                  </List.Item>
                )}
              />
            ) : (
              <Empty
                image={Empty.PRESENTED_IMAGE_SIMPLE}
                description="团队还没有成员，点右上角「邀请团队成员」开始"
              >
                <Button type="primary" icon={<UserAddOutlined />} onClick={() => void openInvite()}>邀请团队成员</Button>
              </Empty>
            )}
          </Card>
        ) : (
          <Card size="small" title="我的主管" loading={loading}>
            {data?.manager ? (
              <Space size={12}>
                <Avatar size={44}>{data.manager.name.slice(0, 1)}</Avatar>
                <Space direction="vertical" size={0}>
                  <Typography.Text strong style={{ fontSize: 15 }}>{data.manager.name}</Typography.Text>
                  <Typography.Text type="secondary">
                    {data.manager.role_name || ROLE_LABEL[data.manager.role] || data.manager.role} · {data.manager.username}
                  </Typography.Text>
                </Space>
              </Space>
            ) : (
              <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="尚未加入团队，等待主管邀请" />
            )}
          </Card>
        )}

        {/* 我发出的、等待对方处理 */}
        {!!data?.outgoing.length && (
          <Card size="small" title="等待对方处理">
            <List
              dataSource={data.outgoing}
              renderItem={(r) => (
                <List.Item
                  actions={[
                    <Popconfirm key="c" title="确认撤回？" onConfirm={() => void doCancel(r)}>
                      <Button size="small" type="text">撤回</Button>
                    </Popconfirm>,
                  ]}
                >
                  <List.Item.Meta
                    title={rowMeta(r)}
                    description={
                      <Space direction="vertical" size={2}>
                        <span>{r.kind === "invite" ? "等待对方确认是否入队" : "等待主管确认是否同意离队"}</span>
                        {r.message && <Typography.Text type="secondary">留言：{r.message}</Typography.Text>}
                      </Space>
                    }
                  />
                </List.Item>
              )}
            />
          </Card>
        )}

        {/* 历史记录 */}
        <Card size="small" title="最近记录" loading={loading}>
          {data && data.history.length > 0 ? (
            <List
              dataSource={data.history}
              renderItem={(r) => (
                <List.Item>
                  <List.Item.Meta title={rowMeta(r)} description={r.message || undefined} />
                </List.Item>
              )}
            />
          ) : (
            <Typography.Text type="secondary">暂无记录</Typography.Text>
          )}
        </Card>
      </Space>

      <Modal
        title="邀请团队成员"
        open={inviteOpen}
        onOk={() => void submitInvite()}
        confirmLoading={saving}
        onCancel={() => setInviteOpen(false)}
        okText="发送邀请"
        destroyOnClose
      >
        <Form form={inviteForm} layout="vertical">
          <Form.Item name="sales_id" label="选择成员" rules={[{ required: true, message: "请选择要邀请的成员" }]}>
            <Select
              showSearch
              placeholder="搜索姓名或账号"
              optionFilterProp="label"
              options={candidates.map((c) => ({
                value: c.id,
                disabled: !!c.pending_invite_id,
                label: `${c.name}（${c.username}）${c.manager_name ? ` · 现属 ${c.manager_name}` : " · 暂无主管"}${c.pending_invite_id ? " · 已邀请待确认" : ""}`,
              }))}
              notFoundContent="没有可邀请的成员（可能都已在你的团队，或角色未开放「可入队」）"
            />
          </Form.Item>
          <Form.Item name="message" label="留言（选填）">
            <Input.TextArea rows={3} maxLength={200} showCount placeholder="例如：加入后一起跟华东区的客户" />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        title="申请离开团队"
        open={leaveOpen}
        onOk={() => void submitLeave()}
        confirmLoading={saving}
        onCancel={() => setLeaveOpen(false)}
        okText="提交申请"
        destroyOnClose
      >
        <Typography.Paragraph type="secondary">
          提交后由主管确认。同意前你仍归属当前团队、数据范围不变。
        </Typography.Paragraph>
        <Form form={leaveForm} layout="vertical">
          <Form.Item name="message" label="说明（选填）">
            <Input.TextArea rows={3} maxLength={200} showCount placeholder="例如：希望转到其他团队" />
          </Form.Item>
        </Form>
      </Modal>
    </div>
  );
}

import { UndoOutlined, DownloadOutlined } from "@ant-design/icons";
/** 用户管理（04 §2.10，admin）。 */

import { useEffect, useState } from "react";
import {
  Button, Drawer, Form, Input, message, Modal, Select, Space, Switch, Table, Typography, Popconfirm } from "antd";
import { useNavigate } from "react-router-dom";
import { client, errMsg } from "../api/client";
import type { User } from "../api/types";
import { useIsMobile } from "../hooks/useIsMobile";
import { MobileCards } from "../components/MobileCards";
import { PermMatrix } from "../components/PermMatrix";

interface RoleOption {
  id: number;
  code: string;
  name: string;
  is_locked?: boolean;
}

/** 角色库接口不可用时（如主管只读场景）兜底为内置四角色 */
const FALLBACK_ROLES: RoleOption[] = [
  { id: 0, code: "admin", name: "管理员", is_locked: true },
  { id: 0, code: "manager", name: "销售主管", is_locked: false },
  { id: 0, code: "sales", name: "销售", is_locked: false },
  { id: 0, code: "ops", name: "交付/运营", is_locked: false },
];

export default function Users() {
  const [users, setUsers] = useState<User[]>([]);
  const me = JSON.parse(localStorage.getItem("crm_user") || "{}");
  const myId = me.id;  // 黑盒 NEW-06
  const myIsAdmin = !!me.is_admin;
  const navigate = useNavigate();
  const [roleOptions, setRoleOptions] = useState<RoleOption[]>(FALLBACK_ROLES);
  const isAdminRole = (code: string) => !!roleOptions.find((r) => r.code === code && r.is_locked);
  const [createOpen, setCreateOpen] = useState(false);
  // R13 权限配置
  const [permTarget, setPermTarget] = useState<User | null>(null);
  const [permData, setPermData] = useState<Record<string, string> | null>(null);
  const [permSaving, setPermSaving] = useState(false);
  // R13 二期：字段级 ACL
  const [aclTab, setAclTab] = useState<"actions" | "fields">("actions");
  const [fieldAcls, setFieldAcls] = useState<Record<string, string>>({});
  const [fieldDefs, setFieldDefs] = useState<Record<string, { field: string; label: string }[]>>({});
  const [scopeUsers, setScopeUsers] = useState<Record<string, number[]>>({});

  // R15：角色下拉改读角色库（管理员能建自定义角色）
  useEffect(() => {
    client
      .get<RoleOption[]>("/roles/options")
      .then((r) => { if (r.data?.length) setRoleOptions(r.data); })
      .catch(() => { /* 保留兜底四角色 */ });
  }, []);

  const openPerms = async (u: User) => {
    try {
      setAclTab("actions");
      const { data } = await client.get(`/users/${u.id}/permissions`);
      setPermTarget(u);
      setPermData(data.permissions || {});
      const su = await client.get(`/users/${u.id}/scope-users`);
      const suMap: Record<string, number[]> = {};
      // 把 target_ids 广播到所有 custom scope 的权限点上（当前粒度：per-user 全局生效）
      for (const [k, v] of Object.entries(data.permissions || {})) {
        if (v === "custom") suMap[k] = su.data.target_ids || [];
      }
      setScopeUsers(suMap);
      const fa = await client.get(`/users/${u.id}/field-acls`);
      setFieldAcls(fa.data.acls || {});
      setFieldDefs(fa.data.defs || {});
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  const setPerm = (key: string, v: string) => {
    setPermData((d) => ({ ...(d || {}), [key]: v }));
  };

  const savePerms = async () => {
    if (!permTarget) return;
    setPermSaving(true);
    try {
      await client.put(`/users/${permTarget.id}/permissions`, { permissions: permData });
      await client.put(`/users/${permTarget.id}/field-acls`, { acls: fieldAcls });
      const customPerm = Object.entries(permData ?? {}).find(([, v]) => v === "custom");
      if (customPerm) {
        // 生效范围改为模块级后，同一份「指定成员」名单被多个模块共用（后端按用户全局存）
        const ids = Object.values(scopeUsers).find((a) => a && a.length) || [];
        await client.put(`/users/${permTarget.id}/scope-users`, { target_ids: ids });
      }
      message.success(`已保存「${permTarget.name}」的权限，即时生效`);
      setPermTarget(null);
    } catch (e) {
      message.error(errMsg(e));
    } finally {
      setPermSaving(false);
    }
  };

  // R13：一键恢复角色默认（清空全部个人覆盖，含操作权限+字段 ACL）
  const resetPerms = async () => {
    if (!permTarget) return;
    setPermSaving(true);
    try {
      await client.put(`/users/${permTarget.id}/permissions`, { permissions: {} });
      await client.put(`/users/${permTarget.id}/field-acls`, { acls: {} });
      message.success(`已恢复「${permTarget.name}」为角色默认权限`);
      setPermTarget(null);
    } catch (e) {
      message.error(errMsg(e));
    } finally {
      setPermSaving(false);
    }
  };
  const [resetTarget, setResetTarget] = useState<User | null>(null);
  const [form] = Form.useForm();
  const [resetForm] = Form.useForm();
  const isMobile = useIsMobile();

  const fetchUsers = () => {
    client
      .get<User[]>("/users")
      .then((r) => setUsers(r.data))
      .catch((e) => message.error(errMsg(e)));
  };

  useEffect(fetchUsers, []);

  const patch = async (id: number, values: object) => {
    try {
      await client.patch(`/users/${id}`, values);
      message.success("已更新");
      fetchUsers();
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  /** 重置他人密码：正式表单校验（≥8 位）+ 可读报错，成功后提示用新密码登录。 */
  const submitReset = async () => {
    if (!resetTarget) return;
    const values = await resetForm.validateFields();
    try {
      await client.patch(`/users/${resetTarget.id}`, { password: values.password });
      message.success(`已重置 ${resetTarget.username} 的密码，请告知本人用新密码登录`);
      resetForm.resetFields();
      setResetTarget(null);
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  return (
    <div className="page">
      <div className="page-header">
        <Typography.Title level={4}>用户管理</Typography.Title>
        <Space>
          {myIsAdmin && <Button onClick={() => navigate("/roles")}>角色管理</Button>}
          {myIsAdmin && (
            <>
              <Button icon={<DownloadOutlined />} href="/crm-user-manual.pdf" target="_blank" download>
                下载使用手册(PDF)
              </Button>
              <Button type="link" size="small" href="/crm-user-manual.md" target="_blank" download>
                Markdown 源文件
              </Button>
            </>
          )}
          <Button
            type="primary"
            onClick={() => {
              const def = roleOptions.find((r) => r.code === "sales")?.code || roleOptions[0]?.code;
              if (def) form.setFieldsValue({ role: def });
              setCreateOpen(true);
            }}
          >
            新建用户
          </Button>
        </Space>
      </div>
      {isMobile ? (
        <MobileCards
          items={users}
          renderItem={(r) => (
            <>
              <div className="mobile-card-title">{r.name}（{r.username}）</div>
              <div className="mobile-card-line">
                角色：{" "}
                <Select
                  size="small" value={r.role} style={{ width: 110 }}
                  disabled={r.id === myId}
                  options={roleOptions.map((x) => ({ value: x.code, label: x.name }))}
                  onChange={(role) => void patch(r.id, { role })}
                />
              </div>
              <div className="mobile-card-line">
                状态：{" "}
                <Switch
                  size="small" checked={r.is_active}
                  disabled={r.id === myId}
                  onChange={(is_active) => void patch(r.id, { is_active })}
                />
              </div>
              <div className="mobile-card-actions">
                <Button size="small" type="primary" ghost onClick={() => void openPerms(r)}>权限</Button>
                <Button size="small" onClick={() => setResetTarget(r)}>重置密码</Button>
              </div>
            </>
          )}
        />
      ) : (
        <Table
          rowKey="id" dataSource={users}
          scroll={{ x: 1200 }}
          columns={[
            { title: "ID", dataIndex: "id", width: 60 },
            { title: "用户名", dataIndex: "username" },
            { title: "姓名", dataIndex: "name" },
            {
              title: "角色", dataIndex: "role",
              render: (v: string, r: User) => (
                <Select
                  size="small" value={v} style={{ width: 110 }}
                  disabled={r.id === myId}  /* 黑盒 NEW-06：不能改自己的角色 */
                  options={roleOptions.map((x) => ({ value: x.code, label: x.name }))}
                  onChange={(role) => void patch(r.id, { role })}
                />
              ),
            },
            {
              title: "状态", dataIndex: "is_active",
              render: (v: boolean, r: User) => (
                <Switch
                  checked={v}
                  disabled={r.id === myId}  /* 黑盒 NEW-06：不能停用自己 */
                  onChange={(is_active) => void patch(r.id, { is_active })}
                />
              ),
            },
            {
              title: "操作",
              render: (_: unknown, r: User) => (
                <Space>
                  <Button size="small" onClick={() => setResetTarget(r)}>重置密码</Button>
                  {myIsAdmin && (
                    <Button size="small" type="primary" ghost onClick={() => void openPerms(r)}>权限</Button>
                  )}
                  {/* 线上需求：删除账号；仅管理员可操作，管理员角色行与自己行不显示（后端同样强制） */}
                  {!isAdminRole(r.role) && r.id !== myId && (
                    <Button
                      size="small" danger
                      onClick={() =>
                        Modal.confirm({
                          title: `删除账号「${r.name}（${r.username}）」？`,
                          content: "仅允许删除名下没有任何业务数据（客户/线索/机会/订单/交付/跟进）的账号，删除后不可恢复。",
                          okText: "删除",
                          okButtonProps: { danger: true },
                          onOk: async () => {
                            try {
                              await client.delete(`/users/${r.id}`);
                              message.success("已删除");
                              fetchUsers();
                            } catch (e) {
                              message.error(errMsg(e));
                            }
                          },
                        })
                      }
                    >
                      删除
                    </Button>
                  )}
                </Space>
              ),
            },
          ]}
        />
      )}
      <Drawer title="新建用户" open={createOpen} onClose={() => setCreateOpen(false)} width="min(400px, 100%)">
        <Form
          form={form} layout="vertical"
          onFinish={async (values) => {
            try {
              await client.post("/users", values);
              message.success("已创建");
              form.resetFields();
              setCreateOpen(false);
              fetchUsers();
            } catch (e) {
              message.error(errMsg(e));
            }
          }}
        >
          <Form.Item
            name="username" label="用户名"
            rules={[
              { required: true, message: "请填写用户名" },
              { pattern: /^[a-zA-Z][a-zA-Z0-9_]{1,49}$/, message: "字母开头,仅字母/数字/下划线(至少2位)" },
            ]}
            extra="登录用,如 zhangsan 或工号,创建后不可改"
          ><Input /></Form.Item>
          <Form.Item name="name" label="姓名" rules={[{ required: true }]}><Input /></Form.Item>
          <Form.Item
            name="password"
            label="密码"
            rules={[{ required: true, min: 8, message: "密码至少 8 位" }]}
            extra="至少 8 位"
          >
            <Input.Password />
          </Form.Item>
          <Form.Item name="role" label="角色" rules={[{ required: true }]}>
            <Select options={roleOptions.map((x) => ({ value: x.code, label: x.name }))} />
          </Form.Item>
          <Form.Item
            name="manager_id"
            label="分管主管（成员 → 带团队角色）"
            extra="可选中任意具备「带团队」权限的账号；设置后该成员的数据归入其团队范围"
          >
            <Select
              allowClear showSearch optionFilterProp="label" placeholder="选择主管（选填）"
              options={users.filter((u) => u.can_lead).map((u) => ({ value: u.id, label: `${u.name}（${u.username}）` }))}
            />
          </Form.Item>
          <Button type="primary" htmlType="submit" block>创建</Button>
        </Form>
      </Drawer>

      <Modal
        title={resetTarget ? `重置 ${resetTarget.name}（${resetTarget.username}）的密码` : ""}
        open={!!resetTarget}
        onOk={submitReset}
        onCancel={() => { resetForm.resetFields(); setResetTarget(null); }}
        okText="确认重置"
        destroyOnClose
      >
        <Form form={resetForm} layout="vertical">
          <Form.Item
            name="password"
            label="新密码"
            rules={[
              { required: true, message: "请输入新密码" },
              { min: 8, message: "密码至少 8 位" },
            ]}
            extra="至少 8 位；重置后请告知本人用新密码登录"
          >
            <Input.Password placeholder="新密码（至少 8 位）" autoFocus />
          </Form.Item>
        </Form>
      </Modal>

        <Modal
          open={!!permTarget}
          onCancel={() => setPermTarget(null)}
          width="min(680px, 100%)"
          title={`权限配置：${permTarget?.name || ""}（${permTarget?.role_name || permTarget?.role || ""}）`}
          footer={null}
          destroyOnClose
        >
          <PermMatrix
            key={permTarget?.id}
            perms={permData}
            onChange={setPerm}
            fields={{
              tab: aclTab,
              onTab: setAclTab,
              defs: fieldDefs,
              acls: fieldAcls,
              onSetField: (k, v) => setFieldAcls((d) => ({ ...d, [k]: v })),
            }}
            scopeUsers={{
              users: scopeUsers,
              onSet: (k, ids) => setScopeUsers((d) => ({ ...d, [k]: ids })),
              targetUserId: permTarget?.id,
              userList: users,
            }}
          />
          <div style={{ display: "flex", justifyContent: "flex-end", alignItems: "center", gap: 8, marginTop: 14, paddingTop: 12, borderTop: "1px solid #f0f1f3" }}>
            <Popconfirm
              title="恢复角色默认权限？"
              description="将清空该账号的全部自定义权限和字段配置，回到角色模板默认值。"
              okText="恢复默认" okButtonProps={{ danger: true }}
              cancelText="取消"
              onConfirm={() => void resetPerms()}
            >
              <Button danger icon={<UndoOutlined />}>恢复默认</Button>
            </Popconfirm>
            <Button onClick={() => setPermTarget(null)}>取消</Button>
            <Button type="primary" loading={permSaving} onClick={() => void savePerms()}>保存权限</Button>
          </div>
        </Modal>
    </div>
  );
}

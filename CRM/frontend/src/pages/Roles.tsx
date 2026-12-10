/** R15：角色管理（自定义角色模板）。

管理员维护角色库：新建（可从现有角色复制）/ 改权限矩阵 / 改名 / 停用。
不提供删除：角色编码是用户角色的取值域，不再需要时一律停用。
权限矩阵与「用户 → 权限配置」共用同一个 PermMatrix 组件。
*/
import { useEffect, useState } from "react";
import {
  Button, Form, Input, message, Modal, Popconfirm, Select, Space, Switch, Table, Tag, Typography,
} from "antd";
import { client, errMsg } from "../api/client";
import { PermMatrix } from "../components/PermMatrix";
import { useIsMobile } from "../hooks/useIsMobile";
import { MobileCards } from "../components/MobileCards";

interface Role {
  id: number;
  code: string;
  name: string;
  description: string | null;
  is_builtin: boolean;
  is_locked: boolean;
  is_active: boolean;
  sort: number;
  user_count: number;
}

export default function Roles() {
  const [roles, setRoles] = useState<Role[]>([]);
  const [loading, setLoading] = useState(false);
  const [createOpen, setCreateOpen] = useState(false);
  const [editTarget, setEditTarget] = useState<Role | null>(null);
  const [permRole, setPermRole] = useState<Role | null>(null);
  const [permData, setPermData] = useState<Record<string, string> | null>(null);
  const [saving, setSaving] = useState(false);
  const [createForm] = Form.useForm();
  const [editForm] = Form.useForm();
  const isMobile = useIsMobile();

  const load = () => {
    setLoading(true);
    client
      .get<Role[]>("/roles")
      .then((r) => setRoles(r.data))
      .catch((e) => message.error(errMsg(e)))
      .finally(() => setLoading(false));
  };
  useEffect(load, []);

  const openPerm = async (r: Role) => {
    try {
      const { data } = await client.get(`/roles/${r.id}/permissions`);
      setPermData(data.permissions || {});
      setPermRole(r);
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  const savePerm = async () => {
    if (!permRole) return;
    setSaving(true);
    try {
      const { data } = await client.put(`/roles/${permRole.id}/permissions`, { permissions: permData });
      message.success(
        data?.affected_users
          ? `已保存，「${permRole.name}」的 ${data.affected_users} 名用户立即生效`
          : `已保存「${permRole.name}」的权限`,
      );
      setPermRole(null);
      load();
    } catch (e) {
      message.error(errMsg(e));
    } finally {
      setSaving(false);
    }
  };

  const create = async () => {
    const values = await createForm.validateFields();
    try {
      const { data } = await client.post<Role>("/roles", values);
      message.success(`已创建角色「${data.name}」，请继续配置它的权限`);
      setCreateOpen(false);
      createForm.resetFields();
      load();
      await openPerm(data);
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  const openEdit = (r: Role) => {
    setEditTarget(r);
    editForm.setFieldsValue({ name: r.name, description: r.description });
  };

  const saveEdit = async () => {
    if (!editTarget) return;
    const values = await editForm.validateFields();
    try {
      await client.put(`/roles/${editTarget.id}`, values);
      message.success("已保存");
      setEditTarget(null);
      load();
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  const toggleActive = async (r: Role, is_active: boolean) => {
    try {
      await client.put(`/roles/${r.id}`, { is_active });
      message.success(is_active ? `已启用「${r.name}」` : `已停用「${r.name}」，已分配的用户权限不变`);
      load();
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  /** 行操作：停用角色不显示「停用」，管理员角色只读；不提供删除（不再需要时停用即可） */
  const actions = (r: Role) => (
    <Space wrap>
      <Button size="small" type="primary" ghost disabled={r.is_locked} onClick={() => void openPerm(r)}>
        权限
      </Button>
      <Button size="small" disabled={r.is_locked} onClick={() => openEdit(r)}>改名</Button>
      {!r.is_locked && (
        <Popconfirm
          title={r.is_active ? `停用「${r.name}」？` : `启用「${r.name}」？`}
          description={r.is_active ? "停用后不再出现在分配下拉里，已在用的人权限不变。" : "启用后可重新分配给用户。"}
          okText={r.is_active ? "停用" : "启用"}
          onConfirm={() => void toggleActive(r, !r.is_active)}
        >
          <Button size="small">{r.is_active ? "停用" : "启用"}</Button>
        </Popconfirm>
      )}
    </Space>
  );

  return (
    <div className="page">
      <div className="page-header">
        <div>
          <Typography.Title level={4} style={{ marginBottom: 0 }}>角色管理</Typography.Title>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            角色决定默认权限；个人「权限配置」可在此之上再做微调。
          </Typography.Text>
        </div>
        <Button type="primary" onClick={() => setCreateOpen(true)}>新建角色</Button>
      </div>

      {isMobile ? (
        <MobileCards
          items={roles}
          renderItem={(r) => (
            <>
              <div className="mobile-card-title">
                {r.name}{r.is_locked ? "（锁定）" : ""}
                {!r.is_active && <Tag style={{ marginLeft: 6 }}>已停用</Tag>}
              </div>
              <div className="mobile-card-line">编码：{r.code}</div>
              <div className="mobile-card-line">人数：{r.user_count}</div>
              {r.description && <div className="mobile-card-line">{r.description}</div>}
              <div className="mobile-card-actions">{actions(r)}</div>
            </>
          )}
        />
      ) : (
        <Table
          rowKey="id" dataSource={roles} loading={loading}
          scroll={{ x: 900 }}
          columns={[
            {
              title: "角色", dataIndex: "name",
              render: (v: string, r: Role) => (
                <Space size={6}>
                  <Typography.Text strong>{v}</Typography.Text>
                  {r.is_locked && <Tag color="gold">锁定</Tag>}
                  {!r.is_active && <Tag>已停用</Tag>}
                </Space>
              ),
            },
            { title: "编码", dataIndex: "code", width: 120, render: (v: string) => <Typography.Text code>{v}</Typography.Text> },
            { title: "说明", dataIndex: "description", ellipsis: true },
            {
              title: "人数", dataIndex: "user_count", width: 80,
              render: (v: number) => (v ? <Typography.Text strong>{v}</Typography.Text> : <Typography.Text type="secondary">0</Typography.Text>),
            },
            {
              title: "状态", dataIndex: "is_active", width: 80,
              render: (v: boolean, r: Role) => (
                <Switch
                  size="small" checked={v} disabled={r.is_locked}
                  onChange={(x) => void toggleActive(r, x)}
                />
              ),
            },
            { title: "操作", width: 300, render: (_: unknown, r: Role) => actions(r) },
          ]}
        />
      )}

      <Modal
        title="新建角色"
        open={createOpen}
        onOk={() => void create()}
        onCancel={() => { setCreateOpen(false); createForm.resetFields(); }}
        okText="创建并配置权限"
        destroyOnClose
      >
        <Form form={createForm} layout="vertical">
          <Form.Item
            name="name" label="角色名称" rules={[{ required: true, message: "请填写角色名称" }]}
            extra="如：售前、渠道经理、客服。名称不可重复"
          >
            <Input placeholder="角色名称" maxLength={50} />
          </Form.Item>
          <Form.Item name="copy_from" label="复制权限自" initialValue="sales" extra="先把已有角色的权限整套复制过来，再按需调整">
            <Select options={roles.map((r) => ({ value: r.code, label: r.name }))} />
          </Form.Item>
          <Form.Item name="description" label="说明">
            <Input.TextArea rows={2} maxLength={200} placeholder="选填，说明这个岗位的职责" />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        title={`修改角色：${editTarget?.name || ""}`}
        open={!!editTarget}
        onOk={() => void saveEdit()}
        onCancel={() => setEditTarget(null)}
        okText="保存"
        destroyOnClose
      >
        <Form form={editForm} layout="vertical">
          <Form.Item name="name" label="角色名称" rules={[{ required: true, message: "请填写角色名称" }]}>
            <Input maxLength={50} />
          </Form.Item>
          <Form.Item name="description" label="说明">
            <Input.TextArea rows={2} maxLength={200} />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        open={!!permRole}
        onCancel={() => setPermRole(null)}
        width="min(680px, 100%)"
        title={`角色权限：${permRole?.name || ""}${permRole?.user_count ? `（${permRole.user_count} 人使用）` : ""}`}
        footer={null}
        destroyOnClose
      >
        <PermMatrix
          key={permRole?.id}
          perms={permData}
          onChange={(k, v) => setPermData((d) => ({ ...d, [k]: v }))}
          allowCustom={false}
          defaultScope="self"
        />
        <div style={{ display: "flex", justifyContent: "flex-end", gap: 8, marginTop: 14, paddingTop: 12, borderTop: "1px solid #f0f1f3" }}>
          <Typography.Text type="secondary" style={{ fontSize: 12, marginRight: "auto" }}>
            {permRole?.user_count
              ? `保存后 ${permRole.user_count} 名用户立即生效（有个人微调的用户不受影响）`
              : "该角色暂无用户"}
          </Typography.Text>
          <Button onClick={() => setPermRole(null)}>取消</Button>
          <Button type="primary" loading={saving} onClick={() => void savePerm()}>保存权限</Button>
        </div>
      </Modal>
    </div>
  );
}

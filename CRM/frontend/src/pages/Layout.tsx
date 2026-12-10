/** 主布局：左侧导航（04 §1）。手机端：顶栏 + 抽屉菜单。含通知铃铛（P3）。 */

import { useEffect, useState } from "react";
import { Outlet, useLocation, useNavigate } from "react-router-dom";
import {
  Avatar, Badge, Button, Drawer, Dropdown, Form, Input, Layout as AntLayout, List, Menu, message, Modal, Popover, Space, Tag, Typography } from "antd";
import {
  AlertOutlined,
  BarChartOutlined,
  BellOutlined,
  CalendarOutlined,
  CheckOutlined,
  CloseOutlined,
  DownOutlined,
  ClusterOutlined,
  FileTextOutlined,
  IdcardOutlined,
  LockOutlined,
  LogoutOutlined,
  MenuOutlined,
  OrderedListOutlined,
  RocketOutlined,
  ScheduleOutlined,
  SettingOutlined,
  ShoppingOutlined,
  TeamOutlined,
  UsergroupAddOutlined,
} from "@ant-design/icons";
import { client, errMsg } from "../api/client";
import type { Notification } from "../api/types";
import { useAuth } from "../stores/auth";
import { useIsMobile } from "../hooks/useIsMobile";
import { usePerms } from "../hooks/usePerms";

const { Sider, Header, Content } = AntLayout;

/** R16-13 通知类型中文名（后端 ntype 是英文枚举，界面上不该裸露）。 */
const NTYPE_TEXT: Record<string, string> = {
  permission_change: "权限调整",
  team_invite: "入队邀请",
  team_leave: "离队申请",
  activity_due: "跟进提醒",
  delivery_due: "交付提醒",
  customer_stale: "客户超期",
  assign: "客户分配",
  lead_assign: "线索分配",
  automation: "自动化",
};
const ntypeText = (t?: string | null) => (t ? NTYPE_TEXT[t] || t : "消息");
const noteTime = (t?: string | null) => (t ? t.slice(0, 16).replace("T", " ") : "");

export default function Layout() {
  const navigate = useNavigate();
  const location = useLocation();
  const { user, logout, refreshMe } = useAuth();
  const isMobile = useIsMobile();
  const [collapsed, setCollapsed] = useState(false);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [notes, setNotes] = useState<Notification[]>([]);
  const [unread, setUnread] = useState(0);
  const [notesOpen, setNotesOpen] = useState(false);  // 手机端消息抽屉（Popover 固定宽度会在窄屏出界）
  const [detail, setDetail] = useState<Notification | null>(null);  // R16-13 消息详情弹窗
  const [pwdOpen, setPwdOpen] = useState(false);
  const [pwdForm] = Form.useForm();
  const role = user?.role || JSON.parse(localStorage.getItem("crm_user") || "{}").role;
  // R13.5 菜单按读权限过滤（read=none 的模块整组隐藏）
  // R15：管理类也改按权限点判断，自定义角色只要被授予对应权限即可见入口
  const { scopeOf } = usePerms((user as unknown as { permissions?: unknown })?.permissions, role, user?.id);
  const canSee = (mod: string) => scopeOf(`${mod}.read`) !== "none";
  const canManage = (mod: string) => scopeOf(`${mod}.manage`) !== "none";
  // R14：主管默认「团队成员」，只有被管理员显式授予「全部」时才出现「全部数据」选项
  const managerCanSeeAll = scopeOf("customers.read") === "all";

  const loadNotes = () => {
    client
      .get("/notifications", { params: { page_size: 10 } })
      .then((r) => {
        setNotes(r.data.items || []);
        setUnread(r.data.unread || 0);
      })
      .catch(() => undefined);
  };

  useEffect(() => {
    loadNotes();
    const timer = setInterval(loadNotes, 60000);  // 每分钟轮询红点
    const onTeamChanged = () => loadNotes();  // 团队页处理完申请后同步铃铛
    window.addEventListener("crm:team-changed", onTeamChanged);
    return () => {
      clearInterval(timer);
      window.removeEventListener("crm:team-changed", onTeamChanged);
    };
  }, []);

  const markAll = async () => {
    await client.post("/notifications/read");
    loadNotes();
  };

  // R14 团队申请：通知里直接同意/拒绝（销售处理入队邀请、主管处理离队申请）
  const isTeamAction = (n: Notification) =>
    !!n.ref_id && (n.ntype === "team_invite" || n.ntype === "team_leave");

  /** R16-13：点通知 → 打开详情弹窗（正文完整可读 + 关联页跳转），并把该条标为已读。 */
  const openDetail = (n: Notification) => {
    setDetail({ ...n, is_read: true });
    if (!n.is_read) {
      client
        .post("/notifications/read", { ids: [n.id] })
        .then(() => loadNotes())
        .catch(() => undefined);
    }
  };

  const respondTeam = async (n: Notification, action: "accept" | "decline") => {
    try {
      await client.post(`/team/requests/${n.ref_id}/respond`, { action });
      await client.post("/notifications/read", { ids: [n.id] });
      message.success(action === "accept" ? "已同意" : "已拒绝");
      await refreshMe();  // 团队关系变化会影响数据范围（team = 自己 + 分管销售）
      loadNotes();
    } catch (e) {
      message.error(errMsg(e));
      loadNotes();
    }
  };

  /** 个人改密（黑盒 BUG-16/NEW-11）：右上角直达，不再只能找管理员重置。 */
  const submitPassword = async () => {
    const values = await pwdForm.validateFields();
    try {
      await client.put("/auth/me/password", {
        old_password: values.old_password,
        new_password: values.new_password,
      });
      message.success("密码已修改，下次登录生效");
      pwdForm.resetFields();
      setPwdOpen(false);
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  // R15：交接单阶段菜单完全由读权限决定（原「ops 特化」分支已删除——
  // 只给客户读权限的岗位，拓单阶段自然只剩客户一项）
  // R13.5 各菜单项的读权限模块（read=none 时隐藏）
  const prospectChildren = [
    ...(canSee("leads") ? [{ key: "/leads", icon: <ClusterOutlined />, label: "线索池" }] : []),
    ...(canSee("customers") ? [{ key: "/customers", icon: <IdcardOutlined />, label: "客户" }] : []),
    ...(canSee("contacts") ? [{ key: "/contacts", icon: <TeamOutlined />, label: "联系人" }] : []),
  ];
  const followChildren = [
    ...(canSee("activities") ? [{ key: "/activities/schedule", icon: <CalendarOutlined />, label: "跟进表" }] : []),
    ...(canSee("opportunities") ? [{ key: "/opportunities", icon: <ScheduleOutlined />, label: "商机库" }] : []),
  ];
  const winChildren = [
    ...(canSee("orders") ? [{ key: "/orders", icon: <OrderedListOutlined />, label: "订单" }] : []),
    ...(canSee("products") ? [{ key: "/products", icon: <ShoppingOutlined />, label: "产品库" }] : []),
  ];
  const deliverChildren = [
    ...(canSee("deliveries") ? [{ key: "/deliveries", icon: <RocketOutlined />, label: "交付" }] : []),
    { key: "/action-templates", icon: <FileTextOutlined />, label: "动作库" },
  ];
  const group = (key: string, icon: React.ReactNode, label: string, children: { key: string; icon: React.ReactNode; label: string }[]) =>
    children.length ? [{ key, icon, label, children }] : [];
  // R11 四阶段业务导航（Base 侧栏分组对齐）：
  // 拓单=客户+联系人 / 跟单=跟进+商机库 / 赢单=订单+产品库 / 交单=交付+动作库
  const items = [
    ...group("stage-prospect", <ClusterOutlined />, "① 拓单阶段", prospectChildren),
    ...group("stage-follow", <CalendarOutlined />, "② 跟单阶段", followChildren),
    ...group("stage-win", <OrderedListOutlined />, "③ 赢单阶段", winChildren),
    ...group("stage-deliver", <RocketOutlined />, "④ 交单阶段", deliverChildren),
    // R16：团队入口按权限点（team.lead=带团队 / team.join=可入队），自定义角色勾上即可见
    ...(scopeOf("team.lead") !== "none" || scopeOf("team.join") !== "none"
      ? [{ key: "/team", icon: <UsergroupAddOutlined />, label: "我的团队" }]
      : []),
    ...(canSee("dashboard") ? [{ key: "/analytics", icon: <BarChartOutlined />, label: "仪表盘" }] : []),
    ...(canSee("audit") ? [{ key: "/audit-logs", icon: <AlertOutlined />, label: "审计日志" }] : []),
    ...(canManage("automation") ? [{ key: "/automation", icon: <SettingOutlined />, label: "自动化" }] : []),
    ...(canManage("numbering") || canManage("dicts") || canManage("users") || canManage("permissions")
      ? [
          { type: "divider" as const },
          ...(canManage("numbering") ? [{ key: "/settings/numbering", icon: <SettingOutlined />, label: "编号规则" }] : []),
          ...(canManage("dicts") ? [{ key: "/settings/dicts", icon: <SettingOutlined />, label: "字典" }] : []),
          ...(canManage("users") ? [{ key: "/settings/users", icon: <TeamOutlined />, label: "用户管理" }] : []),
          ...(canManage("permissions") ? [{ key: "/roles", icon: <TeamOutlined />, label: "角色管理" }] : []),
        ]
      : []),
  ];

  const menu = (
    <Menu
      theme="light"
      mode="inline"
      selectedKeys={[location.pathname]}
      defaultOpenKeys={["stage-prospect", "stage-follow", "stage-win", "stage-deliver"]}
      items={items}
      onClick={({ key }) => {
        navigate(key);
        setDrawerOpen(false);
      }}
    />
  );

  const userMenu = {
    items: [
      {
        key: "password",
        icon: <LockOutlined />,
        label: "修改密码",
        onClick: () => setPwdOpen(true),
      },
      {
        key: "logout",
        icon: <LogoutOutlined />,
        label: "退出登录",
        onClick: () => {
          logout();
          navigate("/login");
        },
      },
    ],
  };

  // 消息列表：桌面气泡与手机抽屉共用一份，保证两端口径一致
  const noteItem = (n: Notification) => (
    <List.Item
      key={n.id}
      className="notif-item"
      onClick={() => openDetail(n)}
    >
      <List.Item.Meta
        title={
          <div className="notif-title" style={{ display: "flex", gap: 8, alignItems: "flex-start" }}>
            <span style={{ flex: 1, minWidth: 0, fontSize: 13, fontWeight: n.is_read ? 400 : 700 }}>
              {n.is_read ? "" : "🔴 "}
              {n.title}
            </span>
            <span className="notif-more">详情 ›</span>
          </div>
        }
        description={
          <div className="notif-body">
            {n.body && <div className="notif-snippet" style={{ fontSize: 12, marginBottom: 2 }}>{n.body}</div>}
            <div>
              {noteTime(n.created_at)}
              <span className="notif-type">{ntypeText(n.ntype)}</span>
            </div>
            {isTeamAction(n) && (
              <Space size={6} style={{ marginTop: 4 }} wrap>
                <Button size="small" type="primary" icon={<CheckOutlined />}
                  onClick={(e) => { e.stopPropagation(); void respondTeam(n, "accept"); }}>
                  同意
                </Button>
                <Button size="small" icon={<CloseOutlined />}
                  onClick={(e) => { e.stopPropagation(); void respondTeam(n, "decline"); }}>
                  拒绝
                </Button>
              </Space>
            )}
            {!isTeamAction(n) && n.link === "/team" && (
              <Button size="small" type="link" style={{ padding: 0, height: 20 }}
                onClick={(e) => { e.stopPropagation(); setNotesOpen(false); navigate("/team"); }}>
                查看团队
              </Button>
            )}
          </div>
        }
      />
    </List.Item>
  );

  const noteList = (
    <List
      size="small"
      dataSource={notes}
      style={{ maxHeight: isMobile ? undefined : 320, overflowY: isMobile ? undefined : "auto" }}
      renderItem={noteItem}
      locale={{ emptyText: "暂无消息" }}
    />
  );

  const title = user?.name || "用户";
  const initial = title.slice(0, 1);

  return (
    <AntLayout style={{ minHeight: "100vh" }}>
      {!isMobile && (
        <Sider
          width={208}
          collapsible collapsed={collapsed} onCollapse={setCollapsed}
          style={{ position: "sticky", top: 0, height: "100vh", overflow: "auto" }}
        >
          <div className="sider-top" aria-hidden="true" />
          {menu}
        </Sider>
      )}
      <AntLayout>
        <Header
          className="app-header"
          style={{
            padding: isMobile ? "0 12px" : "0 24px",
            display: "flex",
            justifyContent: "space-between",
            alignItems: "center",
          }}
        >
          <Space>
            {isMobile && (
              <Button
                type="text"
                aria-label="打开导航菜单"
                icon={<MenuOutlined />}
                onClick={() => setDrawerOpen(true)}
              />
            )}
            {isMobile && <Typography.Text strong>业务运营</Typography.Text>}
          </Space>
          <Space size="middle">
            {isMobile ? (
              <span
                className="head-icon"
                role="button"
                tabIndex={0}
                aria-label="查看消息"
                onClick={() => setNotesOpen(true)}
                onKeyDown={(e) => { if (e.key === "Enter" || e.key === " ") setNotesOpen(true); }}
              >
                <Badge count={unread} size="small">
                  <BellOutlined style={{ fontSize: 17 }} />
                </Badge>
              </span>
            ) : (
              <Popover
                content={
                  <div style={{ width: 340 }}>
                    {noteList}
                    <Button size="small" block onClick={markAll} disabled={unread === 0}>
                      全部标记已读
                    </Button>
                    <div style={{ marginTop: 6, fontSize: 12, color: "var(--muted)", textAlign: "center" }}>
                      点任意消息查看完整内容
                    </div>
                  </div>
                }
                trigger="click"
                placement="bottomRight"
              >
                <span className="head-icon" aria-label="查看消息">
                  <Badge count={unread} size="small">
                    <BellOutlined style={{ fontSize: 17 }} />
                  </Badge>
                </span>
              </Popover>
            )}
            {/* 黑盒 BUG-014：显式下箭头示意可点开（内含修改密码/退出登录） */}
            <Dropdown
              menu={{
                ...userMenu,
                items: [
                  // R14 主管范围切换（仅「带团队」权限且有分管时显示，融入用户菜单）；
                  // R16：按 team.lead 判断，自定义角色带团队时同样可用
                  ...(scopeOf("team.lead") !== "none" && (user as never as { team_members?: unknown[] })?.team_members?.length
                    ? [
                        { key: "_scope_label", label: <Typography.Text type="secondary" style={{ fontSize: 11, padding: "4px 0", display: "block" }}>数据范围</Typography.Text>, disabled: true },
                        ...((managerCanSeeAll ? ["all", "team", "self"] : ["team", "self"]) as readonly ("all" | "team" | "self")[]).map((sv) => ({
                          key: `_scope_${sv}`,
                          icon: <TeamOutlined />,
                          label: (
                            <Space>
                              <span>{sv === "all" ? "全部数据" : sv === "team" ? `团队成员（自己 + ${(user as never as { team_members?: { name: string }[] }).team_members!.length} 名销售）` : "仅自己"}</span>
                              {((user as never as { scope_preference?: string }).scope_preference || (managerCanSeeAll ? "all" : "team")) === sv && <Typography.Text type="success" style={{ fontSize: 11 }}>✓</Typography.Text>}
                            </Space>
                          ),
                          onClick: async () => {
                            try {
                              await client.put("/auth/me/scope", { scope: sv === "all" ? null : sv });
                              message.success(sv === "self" ? "已切换为仅看自己" : sv === "team" ? `已切换为团队成员（自己 + ${(user as never as { team_members?: unknown[] }).team_members!.length} 名分管销售）` : "已恢复全部数据");
                              window.location.reload();
                            } catch (e) {
                              message.error(errMsg(e));
                            }
                          },
                        })),
                        { key: "_scope_divider", type: "divider" as never },
                      ]
                    : []),
                  ...userMenu.items,
                ],
              }}
            >
              <span className="head-user">
                <Avatar size={24}>{initial}</Avatar>
                <span className="head-name">{title}</span>
                <DownOutlined style={{ fontSize: 10, color: "var(--faint)" }} />
              </span>
            </Dropdown>
          </Space>
        </Header>
        <Content>
          <Outlet />
        </Content>
      </AntLayout>

      {isMobile && (
        <Drawer
          placement="left"
          open={drawerOpen}
          onClose={() => setDrawerOpen(false)}
          width={240}
          styles={{ body: { padding: 0 } }}
        >
          {menu}
        </Drawer>
      )}

      {isMobile && (
        <Drawer
          title={unread > 0 ? `消息（${unread} 条未读）` : "消息"}
          placement="right"
          width={Math.min(360, (typeof window !== "undefined" ? window.innerWidth : 375) - 16)}
          open={notesOpen}
          onClose={() => setNotesOpen(false)}
          styles={{ body: { padding: "8px 12px" } }}
          footer={
            <Button size="small" block onClick={markAll} disabled={unread === 0}>
              全部标记已读
            </Button>
          }
        >
          {noteList}
        </Drawer>
      )}

      {/* R16-13 消息详情：列表里只显示两行摘要，点开看完整正文与跳转 */}
      <Modal
        title={
          <Space size={8}>
            <BellOutlined />
            <span>消息详情</span>
            {detail && <Tag style={{ marginInlineEnd: 0 }}>{ntypeText(detail.ntype)}</Tag>}
          </Space>
        }
        open={!!detail}
        onCancel={() => setDetail(null)}
        width={isMobile ? "calc(100vw - 24px)" : 520}
        zIndex={1100}
        footer={
          <Space>
            <Button onClick={() => setDetail(null)}>关闭</Button>
            {/* link 为 / 或空表示没有具体业务页可跳，不显示「前往查看」免得点了回首页 */}
            {detail?.link && detail.link !== "/" && (
              <Button
                type="primary"
                onClick={() => {
                  const to = detail.link as string;
                  setDetail(null);
                  setNotesOpen(false);
                  navigate(to);
                }}
              >
                前往查看
              </Button>
            )}
          </Space>
        }
      >
        {detail && (
          <div>
            <Typography.Title level={5} style={{ marginTop: 0, marginBottom: 4, fontSize: 15 }}>
              {detail.title}
            </Typography.Title>
            <Typography.Text type="secondary" style={{ fontSize: 12 }}>
              {noteTime(detail.created_at)}
            </Typography.Text>
            <div
              style={{
                marginTop: 12,
                padding: "10px 12px",
                background: "#f7f8fa",
                border: "1px solid #eef1f5",
                borderRadius: 8,
                fontSize: 13,
                lineHeight: 1.75,
                whiteSpace: "pre-wrap",
                overflowWrap: "anywhere",
              }}
            >
              {detail.body || "（这条消息没有更多说明）"}
            </div>
            {isTeamAction(detail) && (
              <Space size={8} style={{ marginTop: 12 }}>
                <Button
                  type="primary" size="small" icon={<CheckOutlined />}
                  onClick={async () => { await respondTeam(detail, "accept"); setDetail(null); }}
                >
                  同意
                </Button>
                <Button
                  size="small" icon={<CloseOutlined />}
                  onClick={async () => { await respondTeam(detail, "decline"); setDetail(null); }}
                >
                  拒绝
                </Button>
              </Space>
            )}
          </div>
        )}
      </Modal>

      <Modal
        title="修改密码"
        open={pwdOpen}
        onOk={submitPassword}
        onCancel={() => { pwdForm.resetFields(); setPwdOpen(false); }}
        okText="确认修改"
      >
        <Form form={pwdForm} layout="vertical">
          <Form.Item name="old_password" label="原密码" rules={[{ required: true, message: "请输入原密码" }]}>
            <Input.Password />
          </Form.Item>
          <Form.Item
            name="new_password"
            label="新密码"
            rules={[
              { required: true, message: "请输入新密码" },
              { min: 8, message: "密码至少 8 位" },
            ]}
            extra="至少 8 位，需含两类字符（大小写/数字/符号）"
          >
            <Input.Password />
          </Form.Item>
          <Form.Item
            name="confirm"
            label="确认新密码"
            dependencies={["new_password"]}
            rules={[
              { required: true, message: "请再次输入新密码" },
              ({ getFieldValue }) => ({
                validator: (_, v) =>
                  !v || v === getFieldValue("new_password")
                    ? Promise.resolve()
                    : Promise.reject(new Error("两次输入不一致")),
              }),
            ]}
          >
            <Input.Password />
          </Form.Item>
        </Form>
      </Modal>
    </AntLayout>
  );
}

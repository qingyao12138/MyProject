/** 独立联系人列表（R13 Base 式全字段平铺：序号/姓名/性别/身份/部门/职务/手机/微信/
 * 联系人特征(按维度着色)/关联客户(可点弹客户概览)/创建日期/修改日期 + 行内操作）。 */

import { useCallback, useEffect, useRef, useState } from "react";
import { Button, Input, message, Modal, Pagination, Space, Table, Tag, Typography } from "antd";
import { SearchOutlined } from "@ant-design/icons";
import { client, errMsg, type Page } from "../api/client";
import type { Activity, Contact, Customer } from "../api/types";
import { useAuth, useDict } from "../stores/auth";
import { usePerms } from "../hooks/usePerms";
import { useIsMobile } from "../hooks/useIsMobile";
import { MobileCards } from "../components/MobileCards";
import { useColumnSettings } from "../components/ColumnSettings";
import { FilterBar, type FilterCond, type FilterField } from "../components/FilterBar";
import { DictText } from "../components/DictText";
import { NewTopicsCell } from "../components/NewTopicsCell";
import { ContactDrawer, LinkedDetailModal } from "./CustomerDetail";

// 联系人特征按维度（值前缀 t1_ ~ t10_）着色，同维度同色
const CONTACT_DIM_COLOR: Record<string, string> = {
  "1": "gold", "2": "green", "3": "cyan", "4": "blue", "5": "geekblue",
  "6": "purple", "7": "magenta", "8": "volcano", "9": "orange", "10": "lime",
};
// R16：身份配色覆盖字典 contact_role 全部 7 项（文案一律走字典，这里只管颜色）
const ROLE_COLOR: Record<string, string> = {
  decision_maker: "gold", owner: "blue", handler: "green", influencer: "purple",
  user: "cyan", finance: "orange", other: "default",
};

export default function Contacts() {
  const [data, setData] = useState<Page<Contact>>({ items: [], total: 0, page: 1, page_size: 20 });
  const [loading, setLoading] = useState(false);
  const [contactSelf, setContactSelf] = useState<{ type: "contact"; data: Contact } | null>(null); // R13：卡片弹本人详情
  // R13.5 按钮显隐走权限点（联系人归属随客户，行级归属由后端校验）
  const authUser = useAuth((s) => s.user);
  const { hasPerm } = usePerms(authUser?.permissions, authUser?.role, authUser?.id);
  // R13 飞书式筛选
  const [filterConds, setFilterConds] = useState<FilterCond[]>([]);
  // 搜索栏：姓名 + 关联公司名（300ms 防抖，清空即恢复）
  const [keyword, setKeyword] = useState("");
  const { options, load } = useDict();
  // R14 全字段筛选
  const FILTER_FIELDS: FilterField[] = [
    { key: "name", label: "姓名" },
    { key: "phone", label: "手机" },
    { key: "wechat", label: "微信" },
    { key: "title", label: "职务" },
    { key: "dept", label: "部门", type: "select", options: options("contact_dept").map((o) => ({ value: o.value, label: o.label })) },
    { key: "role", label: "身份", type: "select", options: options("contact_role").map((o) => ({ value: o.value, label: o.label })) },
    { key: "gender", label: "性别", type: "select", options: [{ value: "M", label: "男" }, { value: "F", label: "女" }] },
    { key: "created_at", label: "创建日期", type: "date" },
    { key: "remark", label: "备注" },
  ];
  const isMobile = useIsMobile();
  // 点关联客户 → 客户概览弹窗；点行编辑 → 联系人表单；点跟进 → 该联系人的跟进记录
  const [custDetail, setCustDetail] = useState<{ type: "customer"; data: Customer } | null>(null);
  const [editing, setEditing] = useState<Contact | null>(null);
  const [formOpen, setFormOpen] = useState(false);
  const [followList, setFollowList] = useState<{ contact: Contact; items: Activity[] } | null>(null);
  const [actDetail, setActDetail] = useState<{ type: "activity"; data: Activity } | null>(null);

  const openCustomer = async (id: number) => {
    try {
      const { data } = await client.get<{ customer: Customer }>(`/customers/${id}/360`);
      setCustDetail({ type: "customer", data: data.customer });
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  // R13：跟进联动（同客户/联系人联动语义）——拉该联系人作为沟通对象的跟进记录
  const openFollows = async (r: Contact) => {
    try {
      const { data } = await client.get<Page<Activity>>("/activities", {
        params: { contact_id: r.id, page_size: 50 },
      });
      setFollowList({ contact: r, items: data.items });
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  const fetchList = useCallback(
    async (page = 1, kw?: string) => {
      setLoading(true);
      try {
        const { data } = await client.get<Page<Contact>>("/contacts", {
          params: {
            filters: filterConds.length ? JSON.stringify(filterConds) : undefined,
            keyword: kw || undefined,
            page, page_size: 20,
          },
        });
        setData(data);
      } catch (e) {
        message.error(errMsg(e));
      } finally {
        setLoading(false);
      }
    },
    [filterConds],
  );

  useEffect(() => {
    void load();
    void fetchList(1);
  }, [fetchList, load]);

  // 搜索防抖：停止输入 300ms 后刷新列表（跳过挂载首跑，避免重复请求）
  const keywordInit = useRef(true);
  useEffect(() => {
    if (keywordInit.current) { keywordInit.current = false; return; }
    const t = setTimeout(() => void fetchList(1, keyword.trim() || undefined), 300);
    return () => clearTimeout(t);
  }, [keyword]);

  const remove = (r: Contact) => {
    Modal.confirm({
      title: "删除联系人？",
      content: "有关联机会/订单时不可删除",
      okText: "删除",
      okButtonProps: { danger: true },
      onOk: async () => {
        try {
          await client.delete(`/customers/${r.customer_id}/contacts/${r.id}`);
          message.success("已删除");
          void fetchList(data.page);
        } catch (e) {
          message.error(errMsg(e));
        }
      },
    });
  };

  const filtered = data.items;

  const baseColumns = [
    {
      title: "序号", width: 64, fixed: "left" as const, align: "center" as const,
      render: (_: unknown, __: Contact, i: number) => (data.page - 1) * data.page_size + i + 1,
    },
    {
      title: "姓名", dataIndex: "name", fixed: "left" as const, width: 130,
      render: (v: string, r: Contact) => (
        <span style={{ fontWeight: r.is_primary ? 600 : 400 }} title={r.is_primary ? `${v}（主联系人）` : v}>
          {v}
        </span>
      ),
    },
    {
      // 关联客户：紧跟姓名之后，无背景纯文字（悬停变色），点击弹客户概览
      title: "关联客户", dataIndex: "customer_names", width: 200,
      render: (_: unknown, r: Contact) => {
        const names = r.customer_names || {};
        const main = names[String(r.customer_id)] || `#${r.customer_id}`;
        const extras = (r.extra_customer_ids || []).map((id) => ({ id, name: names[String(id)] || `#${id}` }));
        const linkText = (key: string, text: string, onClick: () => void) => (
          <span key={key} className="plain-link" onClick={onClick}>{text}</span>
        );
        return (
          <Space size={6} wrap>
            {linkText(`c${r.customer_id}`, main, () => void openCustomer(r.customer_id))}
            {extras.map((e) => linkText(`e${e.id}`, e.name, () => void openCustomer(e.id)))}
          </Space>
        );
      },
    },
    {
      title: "性别", dataIndex: "gender", width: 64, align: "center" as const,
      render: (v: string | null) => (v === "M" ? "男" : v === "F" ? "女" : "-"),
    },
    {
      title: "身份", dataIndex: "role", width: 90, align: "center" as const,
      // R16：文案统一取字典 contact_role（原先只映射 4 种，user/finance/other 会露出英文代码）
      render: (v: string | null) => {
        if (!v) return "-";
        const label = options("contact_role").find((o) => o.value === v)?.label ?? v;
        return <Tag color={ROLE_COLOR[v] ?? "default"} style={{ marginInlineEnd: 0 }}>{label}</Tag>;
      },
    },
    {
      title: "部门", dataIndex: "dept", width: 120, align: "center" as const,
      render: (v: string | null) => <DictText type="contact_dept" value={v} />,
    },
    { title: "职务", dataIndex: "title", width: 130, align: "center" as const, ellipsis: true, render: (v: string | null) => v || "-" },
    { title: "手机", dataIndex: "phone", width: 130, align: "center" as const, render: (v: string | null) => v || "-" },
    { title: "微信", dataIndex: "wechat", width: 120, align: "center" as const, ellipsis: true, render: (v: string | null) => v || "-" },
    {
      // 联系人特征：全部标签整体展示，按画像维度着色（同维度同色）
      title: "联系人特征", dataIndex: "profile_tags", width: 300,
      render: (tags: string[] | null) => {
        if (!tags?.length) return "-";
        const dictOpts = options("contact_profile");
        return (
          <Space size={[4, 4]} wrap>
            {tags.map((t) => {
              const dim = t.match(/^t(\d+)_/)?.[1] ?? "";
              const label = dictOpts.find((o) => o.value === t)?.label ?? t;
              return (
                <Tag key={t} color={CONTACT_DIM_COLOR[dim] ?? "default"} style={{ marginInlineEnd: 0 }}>
                  {label}
                </Tag>
              );
            })}
          </Space>
        );
      },
    },
    { title: "创建人", dataIndex: "created_by_name", width: 90, align: "center" as const, render: (v: string | null) => v || "-" },
    {
      title: "创建日期", dataIndex: "created_at", width: 110, align: "center" as const,
      render: (v: string | null) => (v || "").slice(0, 10) || "-",
    },
    {
      title: "修改日期", dataIndex: "updated_at", width: 110, align: "center" as const,
      render: (v: string | null) => (v || "").slice(0, 10) || "-",
    },
    {
      // 跟进：点击弹该联系人的跟进记录（联动跟进表），未跟进置灰不可点
      title: "跟进", dataIndex: "follow_count", width: 120, align: "center" as const,
      render: (v: number | undefined, r: Contact) =>
        v ? (
          <span className="plain-link" onClick={() => void openFollows(r)}>
            {v} 次 · {(r.last_follow_at || "").slice(5, 10).replace("-", "/")}
          </span>
        ) : (
          <Typography.Text type="secondary">未跟进</Typography.Text>
        ),
    },
    {
      title: "操作", width: 130, fixed: "right" as const, align: "center" as const,
      render: (_: unknown, r: Contact) => (
        <Space size={4}>
          {hasPerm("contacts.update") && <Button size="small" onClick={() => { setEditing(r); setFormOpen(true); }}>编辑</Button>}
          {hasPerm("contacts.delete") && <Button size="small" danger onClick={() => remove(r)}>删除</Button>}
        </Space>
      ),
    },
  ];
  // R13 列设置（冻结/隐藏，右键表头）
  const { columns, onHeaderContextMenu, panel } = useColumnSettings("contacts", baseColumns);

  return (
    <div className="page">
      <div className="page-header">
        <Typography.Title level={4}>联系人</Typography.Title>
        <Space>
          <Input
            allowClear
            prefix={<SearchOutlined style={{ color: "#999" }} />}
            placeholder="搜索姓名 / 公司名"
            style={{ width: 200 }}
            value={keyword}
            onChange={(e) => setKeyword(e.target.value)}
          />
          {hasPerm("contacts.create") && <Button type="primary" onClick={() => { setEditing(null); setFormOpen(true); }}>新建联系人</Button>}
          <FilterBar fields={FILTER_FIELDS} value={filterConds} onChange={setFilterConds} />
          {panel}
        </Space>
      </div>
      {isMobile ? (
        <>
          <MobileCards
            items={filtered}
            renderItem={(r) => (
              // R13 修复：点击弹联系人本人详情（原误弹客户）；客户名胶囊单独可点弹客户
              <div className="mc" style={{ cursor: "pointer" }} onClick={() => setContactSelf({ type: "contact", data: r })}>
                <div className="mc-head">
                  <span className="mc-title">{r.name}{r.is_primary ? " ⭐" : ""}</span>
                  {r.role && <Tag style={{ marginInlineEnd: 0 }}><DictText type="contact_role" value={r.role} /></Tag>}
                </div>
                <div className="mc-meta">
                  {r.phone && <span>{r.phone}</span>}
                  {r.wechat && <span className="mc-progress">微信 {r.wechat}</span>}
                  <span
                    className="contact-pill"
                    style={{ fontSize: 12, lineHeight: "18px", padding: "0 8px", marginLeft: "auto" }}
                    onClick={(e) => { e.stopPropagation(); void openCustomer(r.customer_id); }}
                  >
                    {Object.values(r.customer_names || {})[0] || `客户#${r.customer_id}`}
                  </span>
                </div>
                {(r.profile_tags?.length ?? 0) > 0 && (
                  <div>
                    <Space size={4} wrap>
                      {r.profile_tags!.slice(0, 3).map((t) => (
                        <DictText key={t} type="contact_profile" value={t} />
                      ))}
                      {r.profile_tags!.length > 3 && <Tag style={{ marginInlineEnd: 0 }}>+{r.profile_tags!.length - 3}</Tag>}
                    </Space>
                  </div>
                )}
                <div className="mc-foot">
                  <Space size={4}>
                    {hasPerm("contacts.update") && <Button size="small" onClick={() => { setEditing(r); setFormOpen(true); }}>编辑</Button>}
                    {hasPerm("contacts.delete") && <Button size="small" danger onClick={() => remove(r)}>删除</Button>}
                  </Space>
                </div>
              </div>
            )}
          />
          <Pagination
            current={data.page} pageSize={data.page_size} total={data.total}
            onChange={(p) => void fetchList(p)} showSizeChanger={false} simple
          />
        </>
      ) : (
        <div onContextMenu={onHeaderContextMenu}>
          <Table
            rowKey="id" loading={loading} columns={columns} dataSource={filtered}
            scroll={{ x: 2200 }}
            pagination={{
              current: data.page, pageSize: data.page_size, total: data.total,
              onChange: (p) => void fetchList(p), showSizeChanger: false,
            }}
          />
        </div>
      )}
      <LinkedDetailModal detail={custDetail} onClose={() => setCustDetail(null)} />
      <LinkedDetailModal detail={actDetail} onClose={() => setActDetail(null)} />
      <LinkedDetailModal detail={contactSelf} onClose={() => setContactSelf(null)} />
      <Modal
        title={followList ? `${followList.contact.name} 的跟进记录（${followList.items.length} 条）` : "跟进记录"}
        open={!!followList} onCancel={() => setFollowList(null)} footer={null}
        width="min(1040px, 100%)"
      >
        {followList && (
          <>
            <Typography.Paragraph type="secondary" style={{ marginBottom: 8 }}>
              点击行查看跟进详情；记录与跟进表实时同步
            </Typography.Paragraph>
            <Table
            rowKey="id" size="small" pagination={false} scroll={{ x: "max-content" }} dataSource={followList.items}
            onRow={(r) => ({ onClick: () => setActDetail({ type: "activity", data: r }), style: { cursor: "pointer" } })}
            columns={[
              { title: "跟单日期", dataIndex: "occurred_at", width: 100, render: (v: string) => (v || "").slice(0, 10) },
              { title: "方式", dataIndex: "method", width: 90, render: (v: string) => <DictText type="touch_method" value={v} /> },
              { title: "客户", dataIndex: "customer_name", width: 150, ellipsis: true },
              // R16-4：沟通内容不折叠、列宽随内容自适应
              { title: "沟通内容", dataIndex: "checklist", render: (_: string[] | null, r: Activity) => <NewTopicsCell row={r} showProgress={false} /> },
              { title: "进度", dataIndex: "progress", width: 70, align: "center" as const, render: (v: number) => (v > 0 ? `${v}/20` : "-") },
              {
                title: "质量", dataIndex: "quality", width: 70,
                render: (v: string | null) =>
                  v ? <Tag color={v === "A" ? "green" : v === "B" ? "orange" : "default"} style={{ marginInlineEnd: 0 }}>{v} 级</Tag> : "-",
              },
            ]}
          />
          </>
        )}
      </Modal>
      <ContactDrawer
        open={formOpen}
        customerId={editing?.customer_id ?? null}
        editing={editing}
        onClose={() => setFormOpen(false)}
        onDone={() => { setFormOpen(false); void fetchList(data.page); }}
      />
    </div>
  );
}

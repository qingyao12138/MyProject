/** 客户列表（04 §2.3）。R13 全平铺定稿：360 抽屉退役，全部信息平铺为表格列
 * （列序对齐用户图2：序号/名称/等级/来源/行业/主营/群体/地址/网址/电话/联系人/特征/修改日期），
 * 操作（编辑/记跟进/联系人/转移）内联到最右侧操作列。 */

import { useCallback, useEffect, useRef, useState, type CSSProperties } from "react";
import {
  Alert, Button, Col, Drawer, Form, Input, message, Modal, Pagination, Popover, Row, Select, Space, Table, Tag, Typography,
} from "antd";
import { SearchOutlined } from "@ant-design/icons";
import { PHONE_MESSAGE, PHONE_PATTERN } from "../utils/validators";
import { client, errMsg, type Page } from "../api/client";
import type { Activity, Contact, Customer, Delivery, DictOption, Opportunity, Order } from "../api/types";
import { useAuth, useDict } from "../stores/auth";
import { usePerms } from "../hooks/usePerms";
import { useIsMobile } from "../hooks/useIsMobile";
import { MobileCards } from "../components/MobileCards";
import { useColumnSettings } from "../components/ColumnSettings";
import { FilterBar, type FilterCond, type FilterField } from "../components/FilterBar";
import { DictText } from "../components/DictText";
import { EllipText as Ellip } from "../components/EllipText";
import { NewTopicsCell } from "../components/NewTopicsCell";
import { ActivityFormDrawer } from "../components/ActivityFormDrawer";
import {
  ContactManageModal, EditCustomerModal, LinkedDetailModal, TransferModal,
} from "./CustomerDetail";

// 超出部分折叠为 +N（Base 多选标签交互）
const fold = <T,>(items: T[], shown = 3) => ({ shown: items.slice(0, shown), rest: items.slice(shown) });

/** 排版优化：长文本点击查看全文（共享组件 EllipText）。 */

// 客户方特征按画像维度（值前缀 c1_ ~ c7_）着色，同维度同色
const FEATURE_DIM_COLOR: Record<string, string> = {
  "1": "gold", "2": "green", "3": "cyan", "4": "blue",
  "5": "geekblue", "6": "purple", "7": "magenta",
  "8": "orange", "9": "volcano", // R13 九维新增：服务特征/合作特征
};

export default function Customers() {
  const [data, setData] = useState<Page<Customer>>({ items: [], total: 0, page: 1, page_size: 20 });
  const [loading, setLoading] = useState(false);
  const [filters, setFilters] = useState<{ grade?: string; keyword?: string }>({});
  // 搜索栏：公司名称（300ms 防抖，清空即恢复）
  const [keyword, setKeyword] = useState("");
  const keywordInit = useRef(true);
  useEffect(() => {
    if (keywordInit.current) { keywordInit.current = false; return; }
    const t = setTimeout(() => setFilters((f) => ({ ...f, keyword: keyword.trim() || undefined })), 300);
    return () => clearTimeout(t);
  }, [keyword]);
  const [createOpen, setCreateOpen] = useState(false);
  const [warning, setWarning] = useState<{ customer_id: number; name: string; reason: string }[]>([]);
  // R13 飞书式筛选
  const [filterConds, setFilterConds] = useState<FilterCond[]>([]);

  // R13：联系人列点击 → 联系人详情；操作列 → 编辑/转移/记跟进/联系人管理
  const [contactDetail, setContactDetail] = useState<
    | { type: "contact"; data: Contact } | { type: "customer"; data: Customer } | { type: "activity"; data: Activity }
    | { type: "opp"; data: Opportunity } | { type: "order"; data: Order } | { type: "delivery"; data: Delivery }
    | null
  >(null);
  const [followList, setFollowList] = useState<{ customer: Customer; items: Activity[] } | null>(null); // R13：跟进时间线
  const [relList, setRelList] = useState<
    { customer: Customer; kind: "opportunities" | "orders" | "deliveries"; items: Opportunity[] | Order[] | Delivery[] } | null
  >(null); // R13：商机/订单/交付联动列表

  // R13：订单编号直开单条订单详情
  const openOrderDetail = async (id: number) => {
    try {
      const { data } = await client.get<Order>(`/orders/${id}`);
      setContactDetail({ type: "order", data });
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  // R13：商机/订单/交付联动——拉该客户对应记录弹列表（行点击进详情）
  const openRelList = async (r: Customer, kind: "opportunities" | "orders" | "deliveries") => {
    try {
      const { data } = await client.get<Page<Opportunity | Order | Delivery>>(`/${kind}`, {
        params: { customer_id: r.id, page_size: 50 },
      });
      setRelList({ customer: r, kind, items: data.items as Opportunity[] | Order[] | Delivery[] });
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  // R13：跟进详情——拉该客户跟进记录弹时间线（行点击进单条详情）
  const openFollows = async (r: Customer) => {
    try {
      const { data } = await client.get<Page<Activity>>("/activities", {
        params: { customer_id: r.id, page_size: 50 },
      });
      setFollowList({ customer: r, items: data.items });
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  // R13：移动卡片整卡点击 → 拉客户概览弹详情（与桌面端联动同款）
  const openCustomerCard = async (id: number) => {
    try {
      const { data } = await client.get<{ customer: Customer }>(`/customers/${id}/360`);
      setContactDetail({ type: "customer", data: data.customer });
    } catch (e) {
      message.error(errMsg(e));
    }
  };
  const [editTarget, setEditTarget] = useState<Customer | null>(null);
  const [transferTarget, setTransferTarget] = useState<Customer | null>(null);
  const [contactManageId, setContactManageId] = useState<number | null>(null);
  const [activityTarget, setActivityTarget] = useState<Customer | null>(null);
  const { options, load } = useDict();
  // R14 全字段筛选（含字典下拉项）
  const FILTER_FIELDS: FilterField[] = [
    { key: "name", label: "客户名称" },
    { key: "industry", label: "所属行业", type: "select", options: options("industry").map((o) => ({ value: o.value, label: o.label })) },
    { key: "source", label: "客户来源", type: "select", options: options("customer_source").map((o) => ({ value: o.value, label: o.label })) },
    { key: "main_business", label: "主营业务" },
    { key: "target_group", label: "面向群体" },
    { key: "address", label: "经营地址" },
    { key: "website", label: "官方网站" },
    { key: "grade", label: "客户等级", type: "select", options: [{ value: "A", label: "A" }, { value: "B", label: "B" }, { value: "C", label: "C" }, { value: "D", label: "D" }] },
    { key: "status", label: "客户状态", type: "select", options: [{ value: "active", label: "有效" }, { value: "lost", label: "流失" }, { value: "frozen", label: "冻结" }] },
    { key: "area", label: "面积", type: "number" },
    { key: "employee_count", label: "员工数", type: "number" },
    { key: "created_at", label: "拓单日期", type: "date" },
    { key: "updated_at", label: "修改日期", type: "date" },
    { key: "remark", label: "备注" },
  ];
  const isMobile = useIsMobile();
  // R13.5 按钮显隐走权限点（sales 模板=只读，ops 客户只读，均自动无写入口）
  const authUser = useAuth((s) => s.user);
  const { hasPerm, canRow } = usePerms(authUser?.permissions, authUser?.role, authUser?.id);
  const canCreate = hasPerm("customers.create");
  const canEdit = (r: Customer) => canRow("customers.update", r.owner_id);

  const fetchList = useCallback(
    async (page = 1) => {
      setLoading(true);
      try {
        const { data } = await client.get<Page<Customer>>("/customers", {
          params: { filters: filterConds.length ? JSON.stringify(filterConds) : undefined, page, page_size: 20, ...filters },
        });
        setData(data);
      } catch (e) {
        message.error(errMsg(e));
      } finally {
        setLoading(false);
      }
    },
    [filters, filterConds],
  );

  useEffect(() => {
    void load();
    void fetchList(1);
  }, [fetchList, load]);

  const openContactDetail = async (customerId: number, contactId: number) => {
    try {
      const { data } = await client.get<Contact[]>(`/customers/${customerId}/contacts`);
      const hit = data.find((c) => c.id === contactId);
      if (!hit) return message.warning("联系人不存在或已被删除");
      setContactDetail({ type: "contact", data: hit });
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  const baseColumns = [
    {
      // 图2 第 1 列：序号（跨页连续）
      title: "序号", width: 64, align: "center" as const,
      render: (_: unknown, __: Customer, i: number) => (data.page - 1) * data.page_size + i + 1,
    },
    {
      // 图2 第 2 列：客户名称（超长点击看全文）
      title: "客户名称", dataIndex: "name", fixed: "left" as const, width: 230,
      ellipsis: { showTitle: false },
      render: (v: string) => <Ellip text={v} />,
    },
    {
      title: "客户来源", dataIndex: "source", width: 110,
      render: (v: string | null) => <DictText type="customer_source" value={v} />,
    },
    {
      title: "所属行业", dataIndex: "industry", width: 110,
      render: (v: string | null) => <DictText type="industry" value={v} />,
    },
    {
      title: "主营业务", dataIndex: "main_business", width: 150, ellipsis: { showTitle: false },
      render: (v: string | null) => (v ? <Ellip text={v} /> : "-"),
    },
    {
      title: "面向群体", dataIndex: "target_group", width: 130, ellipsis: { showTitle: false },
      render: (v: string | null) => (v ? <Ellip text={v} /> : "-"),
    },
    {
      title: "经营地址", dataIndex: "address", width: 210, ellipsis: { showTitle: false },
      render: (v: string | null) => (v ? <Ellip text={v} /> : "暂无"),
    },
    {
      title: "官方网站", dataIndex: "website", width: 190, ellipsis: true,
      render: (v: string | null) =>
        v ? (
          <Typography.Link href={v.startsWith("http") ? v : `https://${v}`} target="_blank">
            {v}
          </Typography.Link>
        ) : "暂无",
    },
    {
      // 联系人：姓名胶囊（主联系人加粗），点击弹详情；超出 +N 点击展开
      title: "联系人", dataIndex: "contacts", width: 190,
      render: (contacts: { id: number; name: string; is_primary?: boolean }[] | null, r: Customer) => {
        if (!contacts?.length) return "-";
        const { shown, rest } = fold(contacts, 2);
        return (
          <Space size={4}>
            {shown.map((c) => (
              <span
                key={c.id}
                className={`contact-pill${c.is_primary ? " is-primary" : ""}`}
                title={c.is_primary ? `${c.name}（主联系人）` : c.name}
                onClick={() => void openContactDetail(r.id, c.id)}
              >
                <span className="contact-name">{c.name}</span>
              </span>
            ))}
            {rest.length > 0 && (
              <Popover content={rest.map((c) => c.name).join("、")} trigger="click" placement="topLeft">
                <span className="contact-more">+{rest.length}</span>
              </Popover>
            )}
          </Space>
        );
      },
    },
    {
      // 客户方特征：全部标签整体展示，按画像维度着色（同维度同色）
      title: "客户方特征", dataIndex: "profile_tags", width: 300,
      render: (tags: string[] | null) => {
        if (!tags?.length) return "-";
        const dictOpts = options("customer_profile");
        return (
          <Space size={[4, 4]} wrap>
            {tags.map((t) => {
              const dim = t.match(/^c(\d)_/)?.[1] ?? "";
              const label = dictOpts.find((o) => o.value === t)?.label ?? t;
              return (
                <Tag key={t} color={FEATURE_DIM_COLOR[dim] ?? "default"} style={{ marginInlineEnd: 0 }}>
                  {label}
                </Tag>
              );
            })}
          </Space>
        );
      },
    },
    // —— 图2 之外的 360 补充信息列 ——
    { title: "拓单人", dataIndex: "owner_name", width: 90, render: (v: string | null, r: Customer) => v || `#${r.owner_id}` },
    { title: "拓单日期", dataIndex: "created_at", width: 110, render: (v: string | null) => (v || "").slice(0, 10) || "-" },
    {
      // R13：修改日期紧随拓单日期
      title: "修改日期", dataIndex: "updated_at", width: 110,
      render: (v: string | null) => (v || "").slice(0, 10) || "-",
    },
    {
      // R13 跟进：点击弹出该客户跟进时间线（行点击进单条详情）
      title: "跟进", dataIndex: "follow_count", width: 120,
      render: (v: number | undefined, r: Customer) =>
        v && v > 0 ? (
          <span className="plain-link" onClick={() => void openFollows(r)}>
            {v} 次 · {(r.last_follow_at || "").slice(5, 10).replace("-", "/")}
          </span>
        ) : (
          <Typography.Text type="secondary">未跟进</Typography.Text>
        ),
    },
    {
      // R13 商机：逐条金额分开显示（每条对应一条商机，不加合计），点击弹商机列表
      title: "商机", dataIndex: "opp_amounts", width: 170,
      render: (_: unknown, r: Customer) => {
        const amounts = r.opp_amounts || [];
        if (amounts.length === 0) return <Typography.Text type="secondary">-</Typography.Text>;
        const show = amounts.slice(0, 2);
        const rest = amounts.length - show.length;
        return (
          <Space size={4} wrap onClick={(e) => e.stopPropagation()}>
            {show.map((amt, i) => (
              <span
                key={i}
                className="plain-link"
                style={{ fontSize: 12 }}
                onClick={() => void openRelList(r, "opportunities")}
              >
                ¥{Number(amt).toLocaleString()}
              </span>
            ))}
            {rest > 0 && (
              <span className="plain-link" style={{ fontSize: 12, color: "#86909c" }} onClick={() => void openRelList(r, "opportunities")}>
                +{rest}
              </span>
            )}
          </Space>
        );
      },
    },
    {
      // R13 订单：每个订单号单独一行（每条对应一张订单），多条竖排展示，超出折叠
      title: "订单", dataIndex: "order_nos", width: 160,
      render: (_: unknown, r: Customer) => {
        const nos = r.order_nos || [];
        if (nos.length === 0) return <Typography.Text type="secondary">-</Typography.Text>;
        const show = nos.slice(0, 2);
        const rest = nos.length - show.length;
        // 竖排每行一个编号；显式截断三件套，防止长编号溢出侵占相邻列
        const lineStyle: CSSProperties = {
          display: "block", maxWidth: 142, fontSize: 12, lineHeight: "20px",
          overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap",
        };
        return (
          <div style={{ width: "100%" }} onClick={(e) => e.stopPropagation()}>
            {show.map((n, idx) => (
              <span
                key={n}
                className="plain-link"
                style={lineStyle}
                onClick={() => {
                  // 点击哪个编号弹哪张订单的详情
                  const oid = (r.order_ids || [])[idx];
                  if (oid) void openOrderDetail(oid);
                }}
              >
                {n}
              </span>
            ))}
            {rest > 0 && (
              <span className="plain-link" style={{ ...lineStyle, color: "#86909c" }} onClick={() => void openRelList(r, "orders")}>
                +{rest} 条
              </span>
            )}
          </div>
        );
      },
    },
    {
      // R13：交付列先占位（逻辑暂不填充，delivery_count 数据已富化待接入）
      title: "交付", dataIndex: "delivery_count", width: 90, align: "center" as const,
      render: () => <Typography.Text type="secondary">-</Typography.Text>,
    },
    { title: "备注", dataIndex: "remark", width: 150, ellipsis: { showTitle: false }, render: (v: string | null) => (v ? <Ellip text={v} /> : "-") },
    {
      // R13：360 操作内联（编辑/记跟进/联系人/转移）——排版优化：单行不换行
      title: "操作", width: 250, fixed: "right" as const,
      render: (_: unknown, r: Customer) => (
        <Space size={4}>
          {canEdit(r) && <Button size="small" onClick={() => setEditTarget(r)}>编辑</Button>}
          {hasPerm("activities.create") && <Button size="small" type="primary" onClick={() => setActivityTarget(r)}>记跟进</Button>}
          {canRow("contacts.update", r.owner_id) && <Button size="small" onClick={() => setContactManageId(r.id)}>联系人</Button>}
          {canRow("customers.transfer", r.owner_id) && <Button size="small" onClick={() => setTransferTarget(r)}>转移</Button>}
        </Space>
      ),
    },
  ];
  // R13 列设置（冻结/隐藏，右键表头）
  const { columns, onHeaderContextMenu, panel } = useColumnSettings("customers", baseColumns);

  return (
    <div className="page">
      <div className="page-header">
        <Typography.Title level={4}>客户</Typography.Title>
        <Space>
          {canCreate && <Button type="primary" onClick={() => setCreateOpen(true)}>新建客户</Button>}
          <Input
            allowClear
            prefix={<SearchOutlined style={{ color: "#999" }} />}
            placeholder="搜索公司名称"
            style={{ width: 200 }}
            value={keyword}
            onChange={(e) => setKeyword(e.target.value)}
          />
          <FilterBar fields={FILTER_FIELDS} value={filterConds} onChange={setFilterConds} />
          {panel}
        </Space>
      </div>
      {warning.length > 0 && (
        <Alert
          type="warning" showIcon closable style={{ marginBottom: 12 }}
          message={`发现 ${warning.length} 个疑似重复客户：${warning.map((w) => w.name).join("、")}`}
          onClose={() => setWarning([])}
        />
      )}
      {isMobile ? (
        <>
          <MobileCards
            items={data.items}
            renderItem={(r) => (
              <div className="mc" style={{ cursor: "pointer" }} onClick={() => void openCustomerCard(r.id)}>
                <div className="mc-head">
                  <span className="mc-title">{r.name}</span>
                  <span className="mc-date">{(r.updated_at || "").slice(0, 10)}</span>
                </div>
                <div className="mc-meta">
                  <span className="contact-pill" style={{ fontSize: 12, lineHeight: "18px", padding: "0 8px" }}>
                    <DictText type="industry" value={r.industry} />
                  </span>
                  <span className="contact-pill" style={{ fontSize: 12, lineHeight: "18px", padding: "0 8px" }}>
                    <DictText type="customer_source" value={r.source} />
                  </span>
                </div>
                {(r.contacts?.length ?? 0) > 0 && (
                  <div>
                    <Space size={4} wrap>
                      {r.contacts!.slice(0, 3).map((c) => (
                        <span
                          key={c.id}
                          className="contact-pill"
                          style={{ fontSize: 12, lineHeight: "18px", padding: "0 8px" }}
                          onClick={(e) => {
                            e.stopPropagation();
                            setContactDetail({ type: "contact", data: { ...c, customer_id: r.id } as Contact });
                          }}
                        >
                          {c.name}
                        </span>
                      ))}
                      {r.contacts!.length > 3 && (
                        <span className="contact-more" style={{ fontSize: 12, lineHeight: "18px", padding: "0 8px" }}>+{r.contacts!.length - 3}</span>
                      )}
                    </Space>
                  </div>
                )}
                {r.main_business && <div className="mc-note"><b>主营</b>{r.main_business}</div>}
                {r.address && <div className="mc-note"><b>地址</b>{r.address}</div>}
                <div className="mc-foot">
                  <span className="mc-muted">点击卡片查看客户详情</span>
                  <Space size={4} wrap>
                    {canEdit(r) && <Button size="small" onClick={(e) => { e.stopPropagation(); setEditTarget(r); }}>编辑</Button>}
                    {hasPerm("activities.create") && <Button size="small" type="primary" onClick={(e) => { e.stopPropagation(); setActivityTarget(r); }}>记跟进</Button>}
                    {canRow("contacts.update", r.owner_id) && <Button size="small" onClick={(e) => { e.stopPropagation(); setContactManageId(r.id); }}>联系人</Button>}
                    {canRow("customers.transfer", r.owner_id) && <Button size="small" onClick={(e) => { e.stopPropagation(); setTransferTarget(r); }}>转移</Button>}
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
            rowKey="id" loading={loading} columns={columns} dataSource={data.items}
            scroll={{ x: 3150 }}
            pagination={{
              current: data.page, pageSize: data.page_size, total: data.total,
              onChange: (p) => void fetchList(p), showSizeChanger: false,
            }}
          />
        </div>
      )}
      <CreateDrawer
        open={createOpen}
        industryOptions={options("industry")}
        sourceOptions={options("customer_source")}
        profileOptions={options("customer_profile")}
        contactRoleOptions={options("contact_role")}
        contactDeptOptions={options("contact_dept")}
        contactProfileOptions={options("contact_profile")}
        onClose={() => setCreateOpen(false)}
        onCreated={(warn) => {
          setCreateOpen(false);
          setWarning(warn || []);
          void fetchList(1);
        }}
      />
      <LinkedDetailModal detail={contactDetail} onClose={() => setContactDetail(null)} />
      <Modal
        title={relList ? `${relList.customer.name} 的${relList.kind === "opportunities" ? "商机" : relList.kind === "orders" ? "订单" : "交付单"}（${relList.items.length} 条）` : ""}
        open={!!relList} onCancel={() => setRelList(null)} footer={null}
        width="min(860px, 100%)"
      >
        <Typography.Paragraph type="secondary" style={{ marginBottom: 8 }}>
          点击行查看详情；数据与对应列表页实时同步
        </Typography.Paragraph>
        {relList?.kind === "opportunities" && (
          <Table
            rowKey="id" size="small" pagination={false} scroll={{ x: 640 }}
            dataSource={relList.items as Opportunity[]}
            onRow={(r) => ({ onClick: () => setContactDetail({ type: "opp", data: r }), style: { cursor: "pointer" } })}
            columns={[
              { title: "商机名称", dataIndex: "name", ellipsis: true },
              { title: "金额", dataIndex: "amount", width: 100, render: (v: number) => `¥${Number(v).toLocaleString()}` },
              { title: "赢率", dataIndex: "win_rate", width: 70, render: (v: number | null) => (v != null ? `${v}%` : "-") },
              { title: "状态", dataIndex: "status", width: 90, render: (v: string) => (v === "open" ? "进行中" : v === "won" ? "已赢单" : "已输单") },
            ]}
          />
        )}
        {relList?.kind === "orders" && (
          <Table
            rowKey="id" size="small" pagination={false} scroll={{ x: 640 }}
            dataSource={relList.items as Order[]}
            onRow={(r) => ({ onClick: () => setContactDetail({ type: "order", data: r }), style: { cursor: "pointer" } })}
            columns={[
              { title: "订单编号", dataIndex: "order_no", width: 150 },
              { title: "客户", dataIndex: "customer_name", ellipsis: true },
              { title: "合同额", dataIndex: "contract_amount", width: 100, render: (v: number) => `¥${Number(v ?? 0).toLocaleString()}` },
              { title: "下单日期", dataIndex: "order_date", width: 100 },
            ]}
          />
        )}
        {relList?.kind === "deliveries" && (
          <Table
            rowKey="id" size="small" pagination={false} scroll={{ x: 640 }}
            dataSource={relList.items as Delivery[]}
            onRow={(r) => ({ onClick: () => setContactDetail({ type: "delivery", data: r }), style: { cursor: "pointer" } })}
            columns={[
              { title: "交付编号", dataIndex: "delivery_no", width: 150 },
              { title: "客户", dataIndex: "customer_name", ellipsis: true },
              { title: "交付日", dataIndex: "deliver_date", width: 100, render: (v: string | null) => v || "-" },
              { title: "状态", dataIndex: "status", width: 90, render: (v: string) => (v === "delivered" ? "已交付" : v === "delivering" ? "交付中" : "待交付") },
            ]}
          />
        )}
      </Modal>
      <Modal
        title={followList ? `${followList.customer.name} 的跟进记录（${followList.items.length} 条）` : "跟进记录"}
        open={!!followList} onCancel={() => setFollowList(null)} footer={null}
        width="min(1040px, 100%)"
      >
        <Typography.Paragraph type="secondary" style={{ marginBottom: 8 }}>
          点击行查看跟进详情；记录与跟进表实时同步
        </Typography.Paragraph>
        <Table
          rowKey="id" size="small" pagination={false} scroll={{ x: "max-content" }} dataSource={followList?.items || []}
          onRow={(r) => ({ onClick: () => setContactDetail({ type: "activity", data: r }), style: { cursor: "pointer" } })}
          columns={[
            { title: "跟单日期", dataIndex: "occurred_at", width: 100, render: (v: string) => (v || "").slice(0, 10) },
            { title: "方式", dataIndex: "method", width: 90, render: (v: string) => <DictText type="touch_method" value={v} /> },
            { title: "沟通对象", dataIndex: "contact_names", width: 130, render: (v: string[] | null) => (v?.length ? v.join("、") : "-") },
            // R16-4：沟通内容不折叠、列宽随内容自适应（标签有多长铺多长，需要时横向滚动）
            { title: "沟通内容", dataIndex: "checklist", render: (_: string[] | null, r: Activity) => <NewTopicsCell row={r} /> },
            { title: "操作人", dataIndex: "owner_name", width: 80 },
          ]}
        />
      </Modal>
      <EditCustomerModal
        open={!!editTarget} customer={editTarget}
        onClose={() => setEditTarget(null)}
        onDone={() => { setEditTarget(null); void fetchList(data.page); }}
      />
      <TransferModal
        open={!!transferTarget} customer={transferTarget}
        onClose={() => setTransferTarget(null)}
        onDone={() => { setTransferTarget(null); void fetchList(data.page); }}
      />
      <ContactManageModal
        open={!!contactManageId} customerId={contactManageId}
        onClose={() => setContactManageId(null)}
        onChanged={() => void fetchList(data.page)}
      />
      <ActivityFormDrawer
        open={!!activityTarget} customerId={activityTarget?.id ?? null}
        onClose={() => setActivityTarget(null)}
        onDone={() => { setActivityTarget(null); void fetchList(data.page); }}
      />
    </div>
  );
}



/** 建档时同步创建的联系人行：字段对齐「新建联系人」表单（关联客户由建档客户替代）。 */
type ContactRow = {
  name: string;
  phone: string;
  wechat?: string;
  role?: string;
  dept?: string;
  title?: string;
  gender?: string;
  profile_tags?: string[];
};

function CreateDrawer(props: {
  open: boolean;
  industryOptions: DictOption[];
  sourceOptions: DictOption[];
  profileOptions: DictOption[];
  contactRoleOptions: DictOption[];
  contactDeptOptions: DictOption[];
  contactProfileOptions: DictOption[];
  onClose: () => void;
  onCreated: (warning?: { customer_id: number; name: string; reason: string }[]) => void;
}) {
  const [form] = Form.useForm();
  const [submitting, setSubmitting] = useState(false);
  // R11：创建客户时同步建立联系人（Base「新增客户」一步建档语义）
  const [contactRows, setContactRows] = useState<ContactRow[]>([
    { name: "", phone: "", role: "decision_maker" },
  ]);
  // 拓单人/拓单日期自动取当前账号与当日（Base 只读自动记录语义）
  const me = JSON.parse(localStorage.getItem("crm_user") || "{}");

  useEffect(() => {
    if (props.open) {
      form.resetFields();  // R12 缺陷B：form 实例值不受 destroyOnClose 影响，重开必须重置
      setContactRows([{ name: "", phone: "", role: "decision_maker" }]);
    }
  }, [props.open, form]);

  return (
    <Drawer title="新建客户（拓单建档）" open={props.open} onClose={props.onClose} width="min(600px, 100%)" destroyOnClose>
      <Form
        form={form} layout="vertical"
        onFinish={async (values) => {
          const badContact = contactRows.some((r) => !r.name.trim() || !r.phone.trim());
          if (badContact) return message.warning("请至少完整填写一行联系人（姓名+电话）");
          // R12 缺陷A：联系人手机号格式与独立弹窗同口径前置校验，阻止「客户建成、联系人静默丢失」
          const badPhoneIdx = contactRows.findIndex((r) => r.phone.trim() && !PHONE_PATTERN.test(r.phone.trim()));
          if (badPhoneIdx >= 0) {
            return message.warning(`第 ${badPhoneIdx + 1} 行联系人${PHONE_MESSAGE}`);
          }
          setSubmitting(true);
          try {
            const { data } = await client.post("/customers", values);
            const cid = data.item.id;
            // 逐条创建联系人（复用联系人端点，含字典校验）
            for (const r of contactRows.filter((x) => x.name.trim())) {
              await client.post(`/customers/${cid}/contacts`, {
                name: r.name.trim(), phone: r.phone.trim(),
                wechat: r.wechat?.trim() || undefined,
                role: r.role || undefined, dept: r.dept || undefined,
                title: r.title?.trim() || undefined, gender: r.gender || undefined,
                profile_tags: r.profile_tags?.length ? r.profile_tags : undefined,
                is_primary: r === contactRows[0],
              });
            }
            message.success(`已建档（拓单人 ${me?.name || ""}），并建立 ${contactRows.length} 位联系人`);
            form.resetFields();
            props.onCreated(data.warning);
          } catch (e) {
            message.error(errMsg(e));
          } finally {
            setSubmitting(false);
          }
        }}
      >
        {/* —— 基本信息 —— */}
        <Form.Item name="name" label="客户名称" rules={[{ required: true, message: "请填写客户名称" }]} style={{ marginBottom: 12 }}>
          <Input maxLength={200} placeholder="如：西安某某科技有限公司" />
        </Form.Item>
        <Row gutter={12}>
          <Col xs={24} sm={12}>
            <Form.Item name="industry" label="所属行业" rules={[{ required: true, message: "请选择所属行业" }]}>
              <Select allowClear showSearch optionFilterProp="label" placeholder="选择行业" style={{ width: "100%" }} options={props.industryOptions} />
            </Form.Item>
          </Col>
          <Col xs={24} sm={12}>
            <Form.Item name="source" label="客户来源" rules={[{ required: true, message: "请选择客户来源" }]}>
              <Select allowClear showSearch optionFilterProp="label" placeholder="选择来源" style={{ width: "100%" }} options={props.sourceOptions} />
            </Form.Item>
          </Col>
          <Col xs={24} sm={12}>
            <Form.Item name="main_business" label="主营业务" rules={[{ required: true, message: "请填写主营业务" }]}>
              <Input placeholder="如：AI 营销服务" />
            </Form.Item>
          </Col>
          <Col xs={24} sm={12}>
            <Form.Item name="target_group" label="面向群体（选填）">
              <Input placeholder="如：中小企业主" />
            </Form.Item>
          </Col>
        </Row>
        <Form.Item name="address" label="经营地址（选填）" style={{ marginBottom: 12 }}>
          <Input placeholder="省市区 + 详细地址" />
        </Form.Item>
        <Form.Item
          name="website" label="官方网址（选填）" style={{ marginBottom: 12 }}
          rules={[
            { type: "url", message: "请输入合法网址（如 https://example.com），或留空显示「暂无」" },
          ]}
        >
          <Input placeholder="https://example.com（留空则显示暂无）" />
        </Form.Item>
        <Form.Item
          name="profile_tags" label="客户方特征（画像 7 维 20 项）" style={{ marginBottom: 16 }}
          rules={[{ required: true, message: "必填：至少选择一项画像标签" }]}
          extra="选项前缀即维度：1 行业地位 / 2 发展态势 / 3 竞争优势 / 4 资产模式 / 5 信用口碑 / 6 决策风格 / 7 采购模式 / 8 服务特征 / 9 合作特征"
        >
          <Select mode="multiple" allowClear showSearch optionFilterProp="label" placeholder="选择画像标签" style={{ width: "100%" }} options={props.profileOptions} />
        </Form.Item>

        {/* —— 联系人：与上方字段同宽同间距，label 在上，多位联系人间虚线分隔 —— */}
        <div style={{ borderTop: "1px solid #f0f0f0", paddingTop: 12, marginBottom: 4, display: "flex", justifyContent: "space-between", alignItems: "baseline", gap: 8 }}>
          <Typography.Text strong>联系人</Typography.Text>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>至少 1 位，第一位为主联系人</Typography.Text>
        </div>
        {contactRows.map((row, idx) => (
          <div
            key={idx}
            style={{
              borderTop: idx === 0 ? "none" : "1px dashed #e8e8e8",
              marginTop: idx === 0 ? 4 : 12,
              paddingTop: idx === 0 ? 0 : 12,
            }}
          >
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 6, minHeight: 24 }}>
              <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                联系人 {idx + 1}{idx === 0 ? " · 主联系人" : ""}
              </Typography.Text>
              {contactRows.length > 1 && (
                <Button size="small" type="text" danger style={{ paddingInline: 4, height: 22 }}
                  onClick={() => setContactRows(contactRows.filter((_, i) => i !== idx))}>
                  删除
                </Button>
              )}
            </div>
            <Row gutter={12}>
              <Col xs={12}>
                <Form.Item label="姓名" style={{ marginBottom: 12 }}>
                  <Input placeholder={idx === 0 ? "主联系人姓名" : "姓名"} value={row.name}
                    onChange={(e) => setContactRows(contactRows.map((r, i) => (i === idx ? { ...r, name: e.target.value } : r)))} />
                </Form.Item>
              </Col>
              <Col xs={12}>
                <Form.Item label="性别" style={{ marginBottom: 12 }}>
                  <Select allowClear style={{ width: "100%" }} placeholder="选择性别" value={row.gender}
                    options={[{ value: "M", label: "男" }, { value: "F", label: "女" }]}
                    onChange={(v) => setContactRows(contactRows.map((r, i) => (i === idx ? { ...r, gender: v } : r)))} />
                </Form.Item>
              </Col>
              <Col xs={12}>
                <Form.Item label="身份" style={{ marginBottom: 12 }}>
                  <Select allowClear showSearch optionFilterProp="label" style={{ width: "100%" }} placeholder="选择身份" value={row.role}
                    options={props.contactRoleOptions}
                    onChange={(v) => setContactRows(contactRows.map((r, i) => (i === idx ? { ...r, role: v } : r)))} />
                </Form.Item>
              </Col>
              <Col xs={12}>
                <Form.Item label="部门" style={{ marginBottom: 12 }}>
                  <Select allowClear showSearch optionFilterProp="label" style={{ width: "100%" }} placeholder="选择部门" value={row.dept}
                    options={props.contactDeptOptions}
                    onChange={(v) => setContactRows(contactRows.map((r, i) => (i === idx ? { ...r, dept: v } : r)))} />
                </Form.Item>
              </Col>
              <Col xs={12}>
                <Form.Item label="职务" style={{ marginBottom: 12 }}>
                  <Input placeholder="如：采购总监（选填）" value={row.title}
                    onChange={(e) => setContactRows(contactRows.map((r, i) => (i === idx ? { ...r, title: e.target.value } : r)))} />
                </Form.Item>
              </Col>
              <Col xs={12}>
                <Form.Item label="手机" style={{ marginBottom: 12 }}>
                  <Input placeholder="11 位手机号" value={row.phone}
                    onChange={(e) => setContactRows(contactRows.map((r, i) => (i === idx ? { ...r, phone: e.target.value } : r)))} />
                </Form.Item>
              </Col>
              <Col xs={12}>
                <Form.Item label="微信" style={{ marginBottom: 12 }}>
                  <Input placeholder="微信号（选填）" value={row.wechat}
                    onChange={(e) => setContactRows(contactRows.map((r, i) => (i === idx ? { ...r, wechat: e.target.value } : r)))} />
                </Form.Item>
              </Col>
              <Col xs={24}>
                <Form.Item label="联系特征" style={{ marginBottom: 12 }}>
                  <Select mode="multiple" allowClear showSearch optionFilterProp="label" placeholder="选填：画像 10 维标签"
                    value={row.profile_tags} options={props.contactProfileOptions}
                    onChange={(v) => setContactRows(contactRows.map((r, i) => (i === idx ? { ...r, profile_tags: v } : r)))} />
                </Form.Item>
              </Col>
            </Row>
          </div>
        ))}
        <Button size="small" type="dashed" block style={{ marginTop: 8 }}
          onClick={() => setContactRows([...contactRows, { name: "", phone: "" }])}>
          ＋ 加一位联系人
        </Button>

        <Button type="primary" htmlType="submit" block loading={submitting} style={{ marginTop: 16 }}>保存建档</Button>
      </Form>
    </Drawer>
  );
}

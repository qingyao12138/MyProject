/** 商机库（R13：按 Base 参考图重排——序号/商机名称/阶段/客户名称/金额/赢率预测(进度条)/
 * 预计成交日/下一步/丢单分析/产品类型(彩色标签)/创建人/创建日期/操作；客户名可点弹客户概览）。 */

import { useCallback, useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Avatar, Button, Drawer, Form, Input, InputNumber, message, Modal, Pagination, Popover, Progress, Select, Slider, Space, Table, Tag, Typography, Upload,
} from "antd";
import { client, errMsg, type Page } from "../api/client";
import type { Activity, Contact, Customer, Delivery, Opportunity, Order, Product } from "../api/types";
import { useIsMobile } from "../hooks/useIsMobile";
import { MobileCards } from "../components/MobileCards";
import { DictText } from "../components/DictText";
import { EllipText } from "../components/EllipText";
import { LinkedDetailModal } from "./CustomerDetail";
import { useColumnSettings } from "../components/ColumnSettings";
import { FilterBar, type FilterCond, type FilterField } from "../components/FilterBar";
import { useAuth, useDict } from "../stores/auth";
import { usePerms } from "../hooks/usePerms";
import { nonNegativeRule } from "../utils/validators";

type LinkDetail = { type: "customer" | "contact" | "activity" | "opp" | "order" | "delivery"; data: Customer | Contact | Activity | Opportunity | Order | Delivery } | null;


/** 阶段彩色标签（Base 单选标签样式） */
const STAGE_COLOR: Record<string, string> = {
  initial_visit: "blue",
  proposal: "cyan",
  quote: "gold",
  negotiation: "purple",
};

/** 产品类型标签色环（无固定码，按下标循环） */
const PRODUCT_COLORS = ["gold", "green", "cyan", "blue", "purple", "magenta"];

export default function Opportunities() {
  const [data, setData] = useState<Page<Opportunity>>({ items: [], total: 0, page: 1, page_size: 20 });
  const [loading, setLoading] = useState(false);
  const [createOpen, setCreateOpen] = useState(false);
  const [customers, setCustomers] = useState<Customer[]>([]);
  const isMobile = useIsMobile();
  // R13.5 按钮显隐走权限点（编辑/转订单按行归属）
  const authUser = useAuth((s) => s.user);
  const { hasPerm, canRow } = usePerms(authUser?.permissions, authUser?.role, authUser?.id);
  const [toOrderTarget, setToOrderTarget] = useState<Opportunity | null>(null);
  const [editTarget, setEditTarget] = useState<Opportunity | null>(null); // R13：商机编辑
  const [loseTarget, setLoseTarget] = useState<Opportunity | null>(null); // R14：标输单（填丢单分析）
  // R13 飞书式筛选
  const [filterConds, setFilterConds] = useState<FilterCond[]>([]);
  const FILTER_FIELDS: FilterField[] = [
    { key: "name", label: "商机名称" },
    { key: "amount", label: "金额", type: "number" },
    { key: "win_rate", label: "赢率预测", type: "number" },
    { key: "priority", label: "优先程度", type: "select", options: [{ value: "high", label: "高" }, { value: "medium", label: "中" }, { value: "low", label: "低" }] },
    { key: "status", label: "状态", type: "select", options: [{ value: "open", label: "进行中" }, { value: "won", label: "已赢单" }, { value: "lost", label: "已输单" }] },
    { key: "stage", label: "商机阶段", type: "select", options: [{ value: "initial_visit", label: "初访" }, { value: "proposal", label: "方案" }, { value: "quote", label: "报价" }, { value: "negotiation", label: "谈判" }] },
    { key: "expected_date", label: "预计成交日期", type: "date" },
    { key: "actual_amount", label: "实际成交金额", type: "number" },
    { key: "actual_date", label: "实际成交日期", type: "date" },
    { key: "next_action", label: "下一步" },
    { key: "competitors", label: "竞争对手" },
    { key: "lost_reason", label: "丢单分析" },
  ];

  const [linkDetail, setLinkDetail] = useState<LinkDetail>(null);
  const [productOptions, setProductOptions] = useState<
    { value: number; label: string; sale_price: number }[]
  >([]);
  const navigate = useNavigate();

  // R13：点客户名拉概览弹客户详情弹窗（与跟进表/联系人表同款联动）
  const openCustomerDetail = async (id: number) => {
    try {
      const { data } = await client.get<{ customer: Customer }>(`/customers/${id}/360`);
      setLinkDetail({ type: "customer", data: data.customer });
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  const fetchList = useCallback(async (page = 1) => {
    setLoading(true);
    try {
      const { data } = await client.get<Page<Opportunity>>("/opportunities", {
        params: { filters: filterConds.length ? JSON.stringify(filterConds) : undefined, page, page_size: 20 },
      });
      setData(data);
    } catch (e) {
      message.error(errMsg(e));
    } finally {
      setLoading(false);
    }
  }, [filterConds]);

  useEffect(() => {
    void fetchList(1);
    client.get<Page<Customer>>("/customers", { params: { page_size: 100 } }).then((r) => setCustomers(r.data.items));
    // R14 修复：新建商机也用产品选项——原先只在「转订单」时拉取，直接新建时下拉为空
    client.get<Page<Product>>("/products", { params: { page_size: 100, status: "on_sale" } }).then((r) =>
      setProductOptions(r.data.items.map((x) => ({ value: x.id, label: `${x.code} ${x.name}`, sale_price: x.sale_price }))),
    );
  }, [fetchList]);

  /** 赢单后转订单入口（产品建议）：先取产品选项再开弹窗。 */
  // R13：商机卡片/列表联动——拉单条商机详情
  const openOppDetail = async (id: number) => {
    try {
      const { data } = await client.get<Opportunity>(`/opportunities/${id}`);
      setLinkDetail({ type: "opp", data });
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  // R13：关联订单联动——拉订单详情弹窗
  const openOrderDetail = async (id: number) => {
    try {
      const { data } = await client.get<Order>(`/orders/${id}`);
      setLinkDetail({ type: "order", data });
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  const openToOrder = async (opp: Opportunity) => {
    const { data } = await client.get<Page<Product>>("/products", { params: { page_size: 100 } });
    setProductOptions(
      data.items.map((x) => ({ value: x.id, label: `${x.code} ${x.name}`, sale_price: x.sale_price })),
    );
    setToOrderTarget(opp);
  };

  const baseColumns = [
    {
      title: "序号", width: 64, fixed: "left" as const, align: "center" as const,
      render: (_: unknown, __: Opportunity, i: number) => (data.page - 1) * data.page_size + i + 1,
    },
    { title: "金额", dataIndex: "amount", width: 110, render: (v: number) => `¥${Number(v).toLocaleString()}` },
    {
      // 关联客户：浅灰胶囊，点击弹客户概览
      title: "关联客户", dataIndex: "customer_name", width: 230,
      render: (v: string | null, r: Opportunity) => (
        <span className="contact-pill" onClick={() => void openCustomerDetail(r.customer_id)}>
          {v || `客户#${r.customer_id}`}
        </span>
      ),
    },
    {
      // 商机类型：意向产品多选彩色标签（超 2 个折叠 +N）
      title: "商机类型", dataIndex: "product_names", width: 200,
      render: (names: string[] | null) => {
        const list = names || [];
        if (list.length === 0) return <Typography.Text type="secondary">-</Typography.Text>;
        const tagOf = (n: string, i: number) => (
          <Tag key={`${n}-${i}`} color={PRODUCT_COLORS[i % PRODUCT_COLORS.length]} style={{ marginInlineEnd: 0 }}>{n}</Tag>
        );
        const rest = list.length - 2;
        return (
          <Space size={4} wrap>
            {list.slice(0, 2).map(tagOf)}
            {rest > 0 && (
              <Popover trigger="click" placement="topLeft" content={<Space size={4} wrap>{list.map(tagOf)}</Space>}>
                <Tag style={{ marginInlineEnd: 0, cursor: "pointer" }}>+{rest}</Tag>
              </Popover>
            )}
          </Space>
        );
      },
    },
    {
      // 优先程度：高/中/低
      title: "优先程度", dataIndex: "priority", width: 96,
      render: (v: string | null) =>
        v ? (
          <Tag color={v === "high" ? "red" : v === "medium" ? "orange" : "blue"} style={{ marginInlineEnd: 0 }}>
            {v === "high" ? "高" : v === "medium" ? "中" : "低"}
          </Tag>
        ) : (
          <Typography.Text type="secondary">-</Typography.Text>
        ),
    },
    {
      // 赢率预测：进度条 + 百分比（统一蓝色填充）
      title: "赢率预测", dataIndex: "win_rate", width: 150,
      render: (v: number | null) =>
        v != null ? (
          <div style={{ display: "flex", alignItems: "center", gap: 8 }}>
            <Progress
              percent={v} size="small" showInfo={false}
              strokeColor="#3b7ff5"
              style={{ width: 90, margin: 0 }}
            />
            <span style={{ fontSize: 12, color: "#4e5969" }}>{v}%</span>
          </div>
        ) : (
          <Typography.Text type="secondary">-</Typography.Text>
        ),
    },
    { title: "预计成交日期", dataIndex: "expected_date", width: 120, render: (v: string | null) => v || "-" },
    {
      // 实际成交金额：手动/补录值优先，回退转订单（即赢单）时的商机金额
      title: "实际成交金额", dataIndex: "actual_amount", width: 120,
      render: (v: number | null, r: Opportunity) =>
        v != null
          ? `¥${Number(v).toLocaleString()}`
          : r.status === "won"
            ? `¥${Number(r.amount).toLocaleString()}`
            : <Typography.Text type="secondary">-</Typography.Text>,
    },
    {
      // 实际成交日期：手动/补录值优先，回退赢单时间
      title: "实际成交日期", dataIndex: "actual_date", width: 120,
      render: (v: string | null, r: Opportunity) =>
        v
          ? String(v).slice(0, 10)
          : r.status === "won" && r.won_at
            ? String(r.won_at).slice(0, 10)
            : <Typography.Text type="secondary">-</Typography.Text>,
    },
    {
      title: "丢单分析", dataIndex: "lost_reason", width: 220, ellipsis: { showTitle: false },
      render: (v: string | null) => (v ? <EllipText text={v} /> : <Typography.Text type="secondary">-</Typography.Text>),
    },
    {
      // R13：本人名下可编辑（仅进行中）；转订单即赢单。R14：+标输单，三钮加宽
      title: "操作", width: 215, align: "center" as const,
      render: (_: unknown, r: Opportunity) =>
        r.status === "lost" ? (
          <Tag style={{ marginInlineEnd: 0 }}>已输单</Tag>
        ) : (
          <Space size={4}>
            {r.status === "open" && canRow("opportunities.update", r.owner_id) && (
              <Button size="small" onClick={() => setEditTarget(r)}>编辑</Button>
            )}
            {r.order_id ? (
              <Button size="small" disabled>已转订单</Button>
            ) : (
              canRow("opportunities.to_order", r.owner_id) && <Button size="small" type="primary" onClick={() => openToOrder(r)}>转订单</Button>
            )}
            {r.status === "open" && canRow("opportunities.update", r.owner_id) && (
              <Button size="small" danger onClick={() => setLoseTarget(r)}>标输单</Button>
            )}
          </Space>
        ),
    },
    {
      // 关联订单：转出的订单编号，点击弹订单详情
      title: "关联订单", dataIndex: "order_no", width: 160,
      render: (v: string | null, r: Opportunity) =>
        v && r.order_id ? (
          <span className="plain-link" onClick={() => void openOrderDetail(r.order_id!)}>{v}</span>
        ) : (
          <Typography.Text type="secondary">-</Typography.Text>
        ),
    },
    {
      // 商机人：该商机由谁创立（头像 + 姓名）
      title: "商机人", dataIndex: "owner_name", width: 110,
      render: (v: string | null, r: Opportunity) =>
        v ? (
          <Space size={6}>
            <Avatar size={20} style={{ backgroundColor: "#c9cdd4", fontSize: 12, flexShrink: 0 }}>{v.slice(0, 1)}</Avatar>
            <span style={{ fontSize: 13 }}>{v}</span>
          </Space>
        ) : `用户#${r.owner_id}`,
    },
    { title: "创建日期", dataIndex: "created_at", width: 110, render: (v: string | null) => (v || "").slice(0, 10) || "-" },
    { title: "修改日期", dataIndex: "updated_at", width: 110, render: (v: string | null) => (v || "").slice(0, 10) || "-" },
  ];

  // R13 列设置（冻结/隐藏，右键表头）——商机库
  const { columns, onHeaderContextMenu, panel } = useColumnSettings("opportunities", baseColumns);

  return (
    <div className="page">
      <div className="page-header">
        <Typography.Title level={4}>商机库</Typography.Title>
        <Space>
          {hasPerm("opportunities.create") && <Button type="primary" onClick={() => setCreateOpen(true)}>新建商机</Button>}
          <FilterBar fields={FILTER_FIELDS} value={filterConds} onChange={setFilterConds} />
          {panel}
        </Space>
      </div>
      {isMobile ? (
        <>
          <MobileCards
            items={data.items}
            renderItem={(r) => (
              // R13：整卡弹商机详情；卡片主名=商机名，客户名降为胶囊副信息（区分两个名字）
              <div className="mc" style={{ cursor: "pointer" }} onClick={() => void openOppDetail(r.id)}>
                <div className="mc-head">
                  <span className="mc-title">{r.name}</span>
                  {r.status === "open" ? (
                    <Tag color={STAGE_COLOR[r.stage] ?? "blue"} style={{ marginInlineEnd: 0 }}><DictText type="opp_stage" value={r.stage} /></Tag>
                  ) : (
                    <Tag color={r.status === "won" ? "green" : undefined} style={{ marginInlineEnd: 0 }}>
                      {r.status === "won" ? "赢单" : "输单"}
                    </Tag>
                  )}
                  <span className="mc-date">{(r.created_at || "").slice(0, 10)}</span>
                </div>
                <div className="mc-meta">
                  <span
                    className="contact-pill"
                    style={{ fontSize: 12, lineHeight: "18px", padding: "0 8px" }}
                    onClick={(e) => { e.stopPropagation(); void openCustomerDetail(r.customer_id); }}
                  >
                    {r.customer_name || `客户#${r.customer_id}`}
                  </span>
                  <span style={{ color: "#1d2129", fontWeight: 600 }}>¥{Number(r.amount).toLocaleString()}</span>
                  {r.win_rate != null && <span className="mc-progress">赢率 {r.win_rate}%</span>}
                  {r.owner_name && <span className="mc-owner">{r.owner_name}</span>}
                </div>
                {(r.product_names?.length ?? 0) > 0 && (
                  <div>
                    <Space size={4} wrap>
                      {r.product_names!.map((n, i) => (
                        <Tag key={`${n}-${i}`} color={PRODUCT_COLORS[i % PRODUCT_COLORS.length]} style={{ marginInlineEnd: 0 }}>{n}</Tag>
                      ))}
                    </Space>
                  </div>
                )}
                {r.expected_date && <div className="mc-note"><b>预计成交</b>{r.expected_date}</div>}
                {r.next_action && <div className="mc-note"><b>下一步</b>{r.next_action}</div>}
                <div className="mc-foot">
                  <Space size={4} wrap>
                    {r.status === "lost" ? (
                      <Tag style={{ marginInlineEnd: 0 }}>已输单</Tag>
                    ) : (
                      <>
                        {r.status === "open" && canRow("opportunities.update", r.owner_id) && (
                          <Button size="small" onClick={() => setEditTarget(r)}>编辑</Button>
                        )}
                        {r.order_id ? (
                          <Button size="small" disabled>已转订单</Button>
                        ) : (
                          canRow("opportunities.to_order", r.owner_id) && <Button size="small" type="primary" onClick={() => openToOrder(r)}>转订单</Button>
                        )}
                        {r.status === "open" && canRow("opportunities.update", r.owner_id) && (
                          <Button size="small" danger onClick={() => setLoseTarget(r)}>标输单</Button>
                        )}
                      </>
                    )}
                  </Space>
                  <span className="mc-muted">{r.owner_name || ""}</span>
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
            size="middle" scroll={{ x: 1940 }}
            pagination={{
              current: data.page, pageSize: data.page_size, total: data.total,
              onChange: (p) => void fetchList(p), showSizeChanger: false,
              showTotal: (t) => `共 ${t} 条商机`,
            }}
          />
        </div>
      )}
      <CreateDrawer
        open={createOpen} customers={customers} productOptions={productOptions}
        onClose={() => setCreateOpen(false)}
        onCreated={() => { setCreateOpen(false); void fetchList(1); }}
      />
      <LinkedDetailModal detail={linkDetail} onClose={() => setLinkDetail(null)} />
      <EditOppModal
        opp={editTarget}
        productOptions={productOptions}
        onClose={() => setEditTarget(null)}
        onDone={() => { setEditTarget(null); void fetchList(data.page); }}
      />
      {/* 黑盒 ORD-02：补齐转订单弹窗——此前 toOrderTarget 被设置后无组件消费，点击「转订单/去建单」无任何反应 */}
      <ToOrderModal
        opp={toOrderTarget}
        productOptions={productOptions}
        onClose={() => setToOrderTarget(null)}
        onDone={() => { setToOrderTarget(null); void fetchList(data.page); navigate("/orders"); }}
      />
      {/* R14：标输单（丢单分析填写入口） */}
      <LoseOppModal
        opp={loseTarget}
        onClose={() => setLoseTarget(null)}
        onDone={() => { setLoseTarget(null); void fetchList(data.page); }}
      />
    </div>
  );
}

/** R14 标输单：填写丢单分析（lost_reason 必填），调 POST /opportunities/{id}/lose。 */
function LoseOppModal(props: { opp: Opportunity | null; onClose: () => void; onDone: () => void }) {
  const [form] = Form.useForm();
  const [saving, setSaving] = useState(false);
  const o = props.opp;

  useEffect(() => {
    if (o) form.resetFields();
  }, [o, form]);

  if (!o) return null;
  return (
    <Modal
      open title={`标输单：${o.name}`} okText="确认输单" confirmLoading={saving}
      okButtonProps={{ danger: true }}
      onCancel={props.onClose}
      onOk={() => void form.submit()}
    >
      <Typography.Paragraph type="secondary" style={{ marginBottom: 8 }}>
        输单后不可恢复，请填写丢单原因（将记入「丢单分析」列，可在筛选中复盘）。
      </Typography.Paragraph>
      <Form form={form} layout="vertical" onFinish={async (values) => {
        setSaving(true);
        try {
          await client.post(`/opportunities/${o.id}/lose`, { lost_reason: values.lost_reason });
          message.success("已标记输单");
          props.onDone();
        } catch (e) {
          message.error(errMsg(e));
        } finally {
          setSaving(false);
        }
      }}>
        <Form.Item name="lost_reason" label="丢单分析" rules={[{ required: true, message: "请填写输单原因" }]}>
          <Input.TextArea rows={3} maxLength={300} showCount placeholder="如：价格高于竞品 20%，客户转向竞争对手" />
        </Form.Item>
      </Form>
    </Modal>
  );
}

/** R13 商机库转订单：直接复用新建订单逻辑——关联客户/关联商机/关联产品从商机预填（可改），
 * 必填=合同总额/收款金额/关联产品/赢单日期，待收款金额=合同−收款只读回显，合同附件选填自动上传。 */
function ToOrderModal(props: {
  opp: Opportunity | null;
  productOptions: { value: number; label: string; sale_price: number }[];
  onClose: () => void;
  onDone: () => void;
}) {
  const [form] = Form.useForm();
  const [customers, setCustomers] = useState<Customer[]>([]);
  const [products, setProducts] = useState<Product[]>([]);
  const [opps, setOpps] = useState<Opportunity[]>([]);
  const [contractFile, setContractFile] = useState<File | null>(null);
  const o = props.opp;

  useEffect(() => {
    if (o) {
      form.resetFields();
      setContractFile(null);
      const wonDate = String(o.actual_date || o.won_at || "").slice(0, 10) || new Date().toISOString().slice(0, 10);
      // R13：客户/商机/产品从商机提取预填；金额预填商机金额，赢单日期预填商机赢单时间
      form.setFieldsValue({
        customer_id: o.customer_id,
        opportunity_id: o.id,
        product_id: o.product_ids?.[0] ?? undefined,
        contract_amount: Number(o.amount) || 0,
        won_at: wonDate,
      });
      client.get<{ items: Customer[] }>("/customers", { params: { page_size: 100 } })
        .then((r) => setCustomers(r.data.items)).catch(() => undefined);
      client.get<{ items: Product[] }>("/products", { params: { page_size: 100, status: "on_sale" } })
        .then((r) => setProducts(r.data.items)).catch(() => undefined);
      client.get<{ items: Opportunity[] }>("/opportunities", { params: { customer_id: o.customer_id, page_size: 100 } })
        .then((r) => setOpps(r.data.items)).catch(() => undefined);
    }
  }, [o, form]);

  const onCustomerChange = (cid: number) => {
    form.setFieldsValue({ opportunity_id: undefined });
    setOpps([]);
    if (cid) {
      client.get<{ items: Opportunity[] }>("/opportunities", { params: { customer_id: cid, page_size: 100 } })
        .then((r) => setOpps(r.data.items)).catch(() => undefined);
    }
  };

  const onProductChange = (productId: number) => {
    const p = products.find((x) => x.id === productId);
    if (p) form.setFieldsValue({ contract_amount: Number(p.sale_price) || 0 });
  };

  const contract = Form.useWatch("contract_amount", form);
  const received = Form.useWatch("received_amount", form);
  const receivable = Math.max((Number(contract) || 0) - (Number(received) || 0), 0);

  return (
    <Modal
      open={!!o} title={`转订单：${o?.name || ""}`} onCancel={props.onClose}
      okText="创建订单" onOk={form.submit}
    >
      <Form form={form} layout="vertical" onFinish={async (values) => {
        try {
          const { data } = await client.post(`/opportunities/${values.opportunity_id}/to-order`, {
            mode: "create",
            product_id: values.product_id,
            quantity: 1,
            amount_before: values.contract_amount,
            amount_after: values.contract_amount,
            contract_amount: values.contract_amount,
            received_amount: values.received_amount,
            won_at: values.won_at,
          });
          if (contractFile) {
            const fd = new FormData();
            fd.append("file", contractFile);
            const orderId = data?.order?.id;
            if (orderId) await client.post(`/orders/${orderId}/contract`, fd).catch(() => undefined);
          }
          props.onDone();
        } catch (e) {
          message.error(errMsg(e));
        }
      }}>
        <Form.Item name="customer_id" label="关联客户" rules={[{ required: true, message: "请选择关联客户" }]}>
          <Select
            showSearch optionFilterProp="label" placeholder="搜索客户"
            options={customers.map((c) => ({ value: c.id, label: c.name }))}
            onChange={onCustomerChange}
          />
        </Form.Item>
        <Form.Item name="product_id" label="关联产品" rules={[{ required: true, message: "请选择产品" }]} extra="更换产品后合同总额自动带出售价">
          <Select
            showSearch optionFilterProp="label" placeholder="选择产品"
            options={products.map((p) => ({ value: p.id, label: `${p.code} ${p.name} · ¥${Number(p.sale_price).toLocaleString()}` }))}
            onChange={onProductChange}
          />
        </Form.Item>
        <Form.Item name="opportunity_id" label="关联商机" rules={[{ required: true, message: "请选择关联商机" }]}>
          <Select
            showSearch optionFilterProp="label" placeholder="选择该客户的商机"
            options={opps.map((x) => ({ value: x.id, label: x.name }))}
          />
        </Form.Item>
        <Form.Item name="contract_amount" label="合同总额/元" rules={[{ required: true, message: "必填" }]}>
          <InputNumber min={0} style={{ width: "100%" }} />
        </Form.Item>
        <Form.Item name="received_amount" label="收款金额/元" rules={[{ required: true, message: "必填" }]}>
          <InputNumber min={0} style={{ width: "100%" }} />
        </Form.Item>
        <Form.Item label="待收款金额/元">
          <Typography.Text strong type={receivable > 0 ? "danger" : undefined}>¥{receivable.toLocaleString()}</Typography.Text>
          <Typography.Text type="secondary" style={{ marginLeft: 8, fontSize: 12 }}>= 合同总额 − 收款金额，不可手动填写</Typography.Text>
        </Form.Item>
        <Form.Item name="won_at" label="赢单日期" rules={[{ required: true, message: "请选择赢单日期" }]}>
          <Input type="date" />
        </Form.Item>
        <Form.Item label="合同附件" extra="支持 pdf / word / jpg / png 等主流格式，≤10MB；保存后自动上传">
          <Upload
            maxCount={1}
            accept=".pdf,.doc,.docx,.xls,.xlsx,.jpg,.jpeg,.png,.gif,.bmp,.txt,.zip"
            beforeUpload={(file) => { setContractFile(file); return false; }}
            onRemove={() => setContractFile(null)}
            fileList={contractFile ? [{ uid: "-1", name: contractFile.name, status: "done" } as never] : []}
          >
            <Button>选择文件</Button>
          </Upload>
        </Form.Item>
      </Form>
    </Modal>
  );
}

function CreateDrawer(props: {
  open: boolean; customers: Customer[];
  productOptions: { value: number; label: string; sale_price: number }[];
  onClose: () => void; onCreated: () => void;
}) {
  const [form] = Form.useForm();
  return (
    <Drawer title="新建机会" open={props.open} onClose={props.onClose} width="min(440px, 100%)">
      <Form
        form={form} layout="vertical"
        initialValues={{}}
        onFinish={async (values) => {
          try {
            await client.post("/opportunities", values);
            message.success("已创建");
            form.resetFields();
            props.onCreated();
          } catch (e) {
            message.error(errMsg(e));
          }
        }}
      >
        {/* R13：必填六项 + 选填三项（用户清单） */}
        <Form.Item name="customer_id" label="关联客户" rules={[{ required: true, message: "请选择关联客户" }]}>
          <Select showSearch optionFilterProp="label" options={props.customers.map((c) => ({ value: c.id, label: c.name }))} />
        </Form.Item>
        <Form.Item name="amount" label="商机金额/元" rules={[...nonNegativeRule("商机金额"), { required: true, message: "必填" }]}>
          <InputNumber min={0} style={{ width: "100%" }} />
        </Form.Item>
        <Form.Item name="product_ids" label="商机类型（关联产品，可多选）" rules={[{ required: true, message: "请选择商机类型" }]}>
          <Select
            mode="multiple" allowClear showSearch optionFilterProp="label"
            options={props.productOptions.map((p) => ({ value: p.value, label: p.label }))}
          />
        </Form.Item>
        <Form.Item name="priority" label="优先程度" rules={[{ required: true, message: "请选择优先程度" }]}>
          <Select
            options={[
              { value: "high", label: "高" },
              { value: "medium", label: "中" },
              { value: "low", label: "低" },
            ]}
          />
        </Form.Item>
        <Form.Item name="win_rate" label="赢率预测（%）" rules={[{ required: true, message: "请拖动选择赢率" }]} initialValue={20}>
          <Slider min={0} max={100} step={1} marks={{ 0: "0%", 25: "25%", 50: "50%", 75: "75%", 100: "100%" }} />
        </Form.Item>
        <Form.Item name="expected_date" label="预计成交日期" rules={[{ required: true, message: "请选择预计成交日期" }]}>
          <Input type="date" />
        </Form.Item>
        <Form.Item name="actual_amount" label="实际成交金额/元（选填，补录已成交）">
          <InputNumber min={0} style={{ width: "100%" }} />
        </Form.Item>
        <Form.Item name="actual_date" label="实际成交日期（选填）">
          <Input type="date" />
        </Form.Item>
        <Button type="primary" htmlType="submit" block>保存</Button>
      </Form>
    </Drawer>
  );
}


/** R13 商机编辑（本人名下、进行中可改）：PATCH /opportunities/{id}。 */
function EditOppModal(props: {
  opp: Opportunity | null;
  productOptions: { value: number; label: string; sale_price: number }[];
  onClose: () => void;
  onDone: () => void;
}) {
  const [form] = Form.useForm();
  const { load } = useDict();
  const [products, setProducts] = useState<Product[]>([]);
  const o = props.opp;

  useEffect(() => {
    if (o) {
      void load();
      form.setFieldsValue({
        name: o.name,
        amount: Number(o.amount) || 0,
        win_rate: o.win_rate ?? undefined,
        expected_date: o.expected_date || undefined,
        priority: o.priority || undefined,
        product_ids: o.product_ids || [],
        next_action: o.next_action || undefined,
      });
      client.get<{ items: Product[] }>("/products", { params: { page_size: 100, status: "on_sale" } })
        .then((r) => setProducts(r.data.items))
        .catch(() => undefined);
    }
  }, [o, form, load]);

  return (
    <Modal
      open={!!o} title={`编辑商机：${o?.name || ""}`} onCancel={props.onClose}
      okText="保存" onOk={() => form.submit()}
    >
      <Form form={form} layout="vertical" onFinish={async (values) => {
        try {
          await client.patch(`/opportunities/${o!.id}`, values);
          message.success("已保存");
          props.onDone();
        } catch (e) {
          message.error(errMsg(e));
        }
      }}>
        <Form.Item name="amount" label="金额（元）"><InputNumber min={0} style={{ width: "100%" }} /></Form.Item>
        <Form.Item name="win_rate" label="赢率预测（%）">
          <Slider min={0} max={100} step={1} marks={{ 0: "0%", 25: "25%", 50: "50%", 75: "75%", 100: "100%" }} />
        </Form.Item>
        <Form.Item name="expected_date" label="预计成交日期"><Input type="date" /></Form.Item>
        <Form.Item name="priority" label="优先程度">
          <Select
            allowClear placeholder="选填"
            options={[
              { value: "high", label: "高" },
              { value: "medium", label: "中" },
              { value: "low", label: "低" },
            ]}
          />
        </Form.Item>
        <Form.Item name="product_ids" label="商机类型（意向产品，可多选）">
          <Select
            mode="multiple" allowClear showSearch optionFilterProp="label"
            options={products.map((p) => ({ value: p.id, label: `${p.code} ${p.name}` }))}
          />
        </Form.Item>
        <Form.Item name="next_action" label="下一步"><Input /></Form.Item>
      </Form>
    </Modal>
  );
}

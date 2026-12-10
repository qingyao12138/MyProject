/** 订单（04 §2.7，P2）：列表 + 新建（自动取号）+ 详情/状态动作条。 */

import { useCallback, useEffect, useState } from "react";
import {
  Button, Drawer, Form, Input, InputNumber, message, Modal,
  Pagination, Popover, Select, Space, Table, Tag, Typography, Upload,
} from "antd";
import { client, errMsg, type Page } from "../api/client";
import type { Customer, Delivery, Opportunity, Order, Product } from "../api/types";
import { useIsMobile } from "../hooks/useIsMobile";
import { useAuth } from "../stores/auth";
import { usePerms } from "../hooks/usePerms";
import { MobileCards } from "../components/MobileCards";
import { useColumnSettings } from "../components/ColumnSettings";
import { FilterBar, type FilterCond, type FilterField } from "../components/FilterBar";
import { DELIVERY_STATUS, meta } from "../components/tagMaps";
import { nonNegativeRule } from "../utils/validators";
import { ProductInfoModal } from "../components/ProductInfoModal";
import { LinkedDetailModal } from "./CustomerDetail";

/** R19：订单状态机已删除，只区分收没收款 */
const PAY_STATUS_MAP: Record<string, { color: string; label: string }> = {
  unpaid: { color: "default", label: "未收款" },
  paid: { color: "green", label: "已收款" },
};

type LinkDetail =
  | { type: "customer"; data: Customer }
  | { type: "order"; data: Order }
  | { type: "opp"; data: Opportunity }
  | { type: "delivery"; data: Delivery }
  | null;

export default function Orders() {
  const [data, setData] = useState<Page<Order>>({ items: [], total: 0, page: 1, page_size: 20 });
  const [loading, setLoading] = useState(false);
  const [createOpen, setCreateOpen] = useState(false);
  const [payTarget, setPayTarget] = useState<Order | null>(null); // 黑盒 BUG-101：列表直达标记支付
  const [editTarget, setEditTarget] = useState<Order | null>(null); // R13：订单编辑
  const [focusProduct, setFocusProduct] = useState<number | null>(null); // R13：关联产品详情弹窗
  // R13 飞书式筛选
  const [filterConds, setFilterConds] = useState<FilterCond[]>([]);
  const FILTER_FIELDS: FilterField[] = [
    { key: "order_no", label: "订单编号" },
    { key: "pay_status", label: "收款状态", type: "select", options: [{ value: "unpaid", label: "未收款" }, { value: "paid", label: "已收款" }] },
    { key: "contract_amount", label: "合同总额", type: "number" },
    { key: "received_amount", label: "收款金额", type: "number" },
    { key: "order_date", label: "下单日期", type: "date" },
    { key: "created_at", label: "创建日期", type: "date" },
    { key: "remark", label: "备注" },
  ];

  const [linkDetail, setLinkDetail] = useState<LinkDetail>(null); // R13：订单编号/客户/商机/交付联动
  const isMobile = useIsMobile();
  // R13.5 按钮显隐走权限点（上传/编辑/转交付按行归属）
  const authUser = useAuth((s) => s.user);
  const { hasPerm, canRow } = usePerms(authUser?.permissions, authUser?.role, authUser?.id);

  // R13：点客户名弹客户概览（与其他表同款联动）
  const openCustomerDetail = async (id: number) => {
    try {
      const { data } = await client.get<{ customer: Customer }>(`/customers/${id}/360`);
      setLinkDetail({ type: "customer", data: data.customer });
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  // R13：关联商机/交付联动——拉单条详情弹窗
  const openOppDetail = async (id: number) => {
    try {
      const { data } = await client.get<Opportunity>(`/opportunities/${id}`);
      setLinkDetail({ type: "opp", data });
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  const openDeliveryDetail = async (id: number) => {
    try {
      const { data } = await client.get<Delivery>(`/deliveries/${id}`);
      setLinkDetail({ type: "delivery", data });
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  const act = async (fn: () => Promise<unknown>, tip: string) => {
    try {
      await fn();
      message.success(tip);
      void fetchList(data.page);
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  const fetchList = useCallback(async (page = 1) => {
    setLoading(true);
    try {
      const { data } = await client.get<Page<Order>>("/orders", { params: { filters: filterConds.length ? JSON.stringify(filterConds) : undefined, page, page_size: 20 } });
      setData(data);
    } catch (e) {
      message.error(errMsg(e));
    } finally {
      setLoading(false);
    }
  }, [filterConds]);

  useEffect(() => {
    void fetchList(1);
  }, [fetchList]);

  const baseColumns = [
    {
      title: "序号", width: 64, fixed: "left" as const, align: "center" as const,
      render: (_: unknown, __: Order, i: number) => (data.page - 1) * data.page_size + i + 1,
    },
    {
      // 订单编号链接样式，点击弹订单详情
      title: "订单编号", dataIndex: "order_no", width: 150, fixed: "left" as const,
      render: (v: string, r: Order) => (
        <span className="plain-link" onClick={() => setLinkDetail({ type: "order", data: r })}>{v}</span>
      ),
    },
    {
      // 关联客户：浅灰胶囊，点击弹客户概览
      title: "关联客户", dataIndex: "customer_name", width: 168,
      render: (v: string | null, r: Order) => (
        <span className="contact-pill" onClick={() => void openCustomerDetail(r.customer_id)}>
          {v || `客户#${r.customer_id}`}
        </span>
      ),
    },
    { title: "合同总额/元", dataIndex: "contract_amount", width: 120, render: (v: number, r: Order) => `¥${Number(v ?? r.amount_after).toLocaleString()}` },
    { title: "收款金额/元", dataIndex: "received_amount", width: 120, render: (v: number) => `¥${Number(v ?? 0).toLocaleString()}` },
    {
      // 待收金额 = 合同总额 − 收款金额（动态计算）
      title: "待收金额/元", dataIndex: "receivable", width: 110,
      render: (v: number | undefined, r: Order) => {
        const val = v ?? (Number(r.contract_amount || 0) - Number(r.received_amount || 0));
        return val > 0 ? <Typography.Text type="danger">¥{Number(val).toLocaleString()}</Typography.Text> : "¥0";
      },
    },
    {
      // 关联产品：多产品彩色标签（超 2 个折叠 +N）
      title: "关联产品", dataIndex: "products", width: 168,
      render: (_: unknown, r: Order) => {
        const list = (r.products?.length ? r.products : [{ product_id: r.product_id, product_name: r.product_name, quantity: 1, price: null }])
          .map((p) => ({ name: p.product_name || `#${p.product_id}`, id: p.product_id }));
        if (list.length === 0) return <Typography.Text type="secondary">-</Typography.Text>;
        // R13：点产品标签就地弹产品详情
        const tagOf = (item: { name: string; id: number }, i: number) => (
          <Tag
            key={`${item.name}-${i}`}
            className="prod-chip"
            title={item.name}
            style={{ cursor: "pointer" }}
            onClick={() => setFocusProduct(item.id)}
          >
            {item.name}
          </Tag>
        );
        const rest = list.length - 1;
        // 只露主产品，其余收进 +N：列宽 168 放不下两个完整产品名，硬塞只能靠省略号，读不出是什么
        return (
          <div className="prod-cell">
            {list.slice(0, 1).map(tagOf)}
            {rest > 0 && (
              <Popover trigger="click" placement="topLeft" content={<Space size={4} wrap>{list.map(tagOf)}</Space>}>
                <Tag className="prod-chip prod-chip-more" style={{ cursor: "pointer" }}>+{rest}</Tag>
              </Popover>
            )}
          </div>
        );
      },
    },
    {
      // 关联商机：点击弹商机详情
      title: "关联商机", dataIndex: "opportunity_name", width: 150, ellipsis: { showTitle: false },
      render: (v: string | null, r: Order) =>
        r.opportunity_id && v ? (
          <span className="plain-link" onClick={() => void openOppDetail(r.opportunity_id!)}>{v}</span>
        ) : (
          <Typography.Text type="secondary">-</Typography.Text>
        ),
    },
    {
      // 合同附件：无文件时上传按钮，有文件时文件名链接 + 重传
      title: "合同附件", dataIndex: "contract_file", width: 130,
      render: (v: string | null, r: Order) => (
        <Space size={6}>
          {v ? (
            <span
              className="plain-link"
              style={{ maxWidth: 100 }}
              onClick={() => window.open(`/uploads/${encodeURIComponent(v)}`, "_blank")}
            >
              {v.length > 24 ? v.slice(-24) : v}
            </span>
          ) : (
            <Typography.Text type="secondary">未上传</Typography.Text>
          )}
          <Upload
            showUploadList={false}
            customRequest={({ file, onSuccess, onError }) => {
              const fd = new FormData();
              fd.append("file", file as File);
              client.post(`/orders/${r.id}/contract`, fd)
                .then(() => { message.success("合同已上传"); onSuccess?.({}); void fetchList(data.page); })
                .catch((e) => { message.error(errMsg(e)); onError?.(e); });
            }}
          >
            {canRow("orders.upload_contract", r.owner_id) && (
              <Button size="small" style={{ padding: "0 8px" }}>{v ? "重传" : "上传"}</Button>
            )}
          </Upload>
        </Space>
      ),
    },
    {
      title: "赢单人", dataIndex: "won_by_name", width: 90,
      render: (v: string | null, r: Order) => v || `用户#${r.owner_id}`,
    },
    { title: "赢单日期", dataIndex: "won_at", width: 100, render: (v: string | null) => (v || "").slice(0, 10) || "-" },
    {
      // R13：本人名下订单可编辑；转交付（已有交付单时置灰）。R19：取消态已不存在，改为看收款状态
      title: "操作", width: 258, align: "center" as const,  // R19：三个按钮（编辑/标记支付/转交付）放得下
      render: (_: unknown, r: Order) => (
        <Space size={4}>
          {canRow("orders.update", r.owner_id) && (
            <Button size="small" onClick={() => setEditTarget(r)}>编辑</Button>
          )}
          {r.pay_status !== "paid" && canRow("orders.mark_paid", r.owner_id) && (
            <Button size="small" type="primary" ghost onClick={() => setPayTarget(r)}>标记支付</Button>
          )}
          {canRow("orders.to_delivery", r.owner_id) && (
            <Button
              size="small" type="primary" disabled={!!r.delivery_id}
              onClick={() => act(() => client.post(`/orders/${r.id}/to-delivery`), "已转交付，可在交付页查看")}
            >
              转交付
            </Button>
          )}
        </Space>
      ),
    },
    {
      // 交付：关联交付表状态（最后一列），点击弹交付详情
      title: "交付", dataIndex: "delivery_status", width: 88,
      render: (v: string | null, r: Order) =>
        v && r.delivery_id ? (
          <Tag
            color={meta(DELIVERY_STATUS, v).color} style={{ marginInlineEnd: 0, cursor: "pointer" }}
            onClick={() => void openDeliveryDetail(r.delivery_id!)}
          >
            {meta(DELIVERY_STATUS, v).label}
          </Tag>
        ) : (
          <Typography.Text type="secondary">-</Typography.Text>
        ),
    },
  ];

  // R13 列设置（冻结/隐藏，右键表头）
  const { columns, onHeaderContextMenu, panel } = useColumnSettings("orders", baseColumns);

  return (
    <div className="page">
      <div className="page-header">
        <Typography.Title level={4}>订单</Typography.Title>
        <Space>
          {hasPerm("orders.create") && <Button type="primary" onClick={() => setCreateOpen(true)}>新建订单</Button>}
          <FilterBar fields={FILTER_FIELDS} value={filterConds} onChange={setFilterConds} />
          {panel}
        </Space>
      </div>
      {isMobile ? (
        <>
          <MobileCards
            items={data.items}
            renderItem={(r) => (
              // R13：整卡点击弹订单详情
              <div className="mc" style={{ cursor: "pointer" }} onClick={() => setLinkDetail({ type: "order", data: r })}>
                <div className="mc-head">
                  <span className="mc-title">{r.order_no}</span>
                  <Tag color={PAY_STATUS_MAP[r.pay_status]?.color} style={{ marginInlineEnd: 0 }}>{PAY_STATUS_MAP[r.pay_status]?.label || r.pay_status}</Tag>
                  <span className="mc-date">{r.order_date}</span>
                </div>
                <div className="mc-meta">
                  <span className="contact-pill" style={{ fontSize: 12, lineHeight: "18px", padding: "0 8px" }}>
                    {r.customer_name || `客户#${r.customer_id}`}
                  </span>
                  <span style={{ color: "#1d2129", fontWeight: 600 }}>¥{Number(r.contract_amount ?? r.amount_after).toLocaleString()}</span>
                </div>
                {r.product_name && <div className="mc-note"><b>产品</b>{r.product_name}</div>}
                {r.delivery_status && (
                  <div className="mc-note"><b>交付</b>{r.delivery_status === "delivered" ? "已交付" : r.delivery_status === "delivering" ? "交付中" : "待交付"}</div>
                )}
                <div className="mc-foot">
                  <span className="mc-muted">点击卡片查看订单详情</span>
                  <Space size={4} wrap>
                    {canRow("orders.update", r.owner_id) && (
                      <Button size="small" onClick={(e) => { e.stopPropagation(); setEditTarget(r); }}>编辑</Button>
                    )}
                    {r.pay_status !== "paid" && canRow("orders.mark_paid", r.owner_id) && (
                      <Button size="small" type="primary" ghost onClick={(e) => { e.stopPropagation(); setPayTarget(r); }}>标记支付</Button>
                    )}
                    {canRow("orders.to_delivery", r.owner_id) && (
                      <Button size="small" type="primary" disabled={!!r.delivery_id}
                        onClick={(e) => { e.stopPropagation(); void act(() => client.post(`/orders/${r.id}/to-delivery`), "已转交付，可在交付页查看"); }}>
                        转交付
                      </Button>
                    )}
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
            scroll={{ x: 1720 }}
            pagination={{
              current: data.page, pageSize: data.page_size, total: data.total,
              onChange: (p) => void fetchList(p), showSizeChanger: false,
            }}
          />
        </div>
      )}
      <CreateOrderDrawer
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        onDone={() => { setCreateOpen(false); void fetchList(1); }}
      />
      <PayModal
        order={payTarget}
        onClose={() => setPayTarget(null)}
        onDone={() => { setPayTarget(null); void fetchList(data.page); }}
      />
      {/* 在订单页点自己家的行，不必再提示"来自订单表" */}
      <LinkedDetailModal detail={linkDetail} onClose={() => setLinkDetail(null)} hideSource />
      <ProductInfoModal productId={focusProduct} onClose={() => setFocusProduct(null)} />
      <EditOrderModal
        order={editTarget}
        onClose={() => setEditTarget(null)}
        onDone={() => { setEditTarget(null); void fetchList(data.page); }}
      />
    </div>
  );
}


/** R13 新建订单：编号自动取号；必填=关联客户/合同总额/收款金额/关联产品/关联商机/赢单日期；
 * 待收款金额=合同−收款（只读回显）；合同附件选填（创建后自动上传，pdf/word/图片等）。 */
function CreateOrderDrawer(props: { open: boolean; onClose: () => void; onDone: () => void }) {
  const [form] = Form.useForm();
  const [customers, setCustomers] = useState<Customer[]>([]);
  const [products, setProducts] = useState<Product[]>([]);
  const [opps, setOpps] = useState<Opportunity[]>([]);
  const [contractFile, setContractFile] = useState<File | null>(null);

  useEffect(() => {
    if (props.open) {
      form.resetFields();
      setContractFile(null);
      setOpps([]);
      client.get<Page<Customer>>("/customers", { params: { page_size: 100 } })
        .then((r) => setCustomers(r.data.items));
      client.get<Page<Product>>("/products", { params: { page_size: 100, status: "on_sale" } })
        .then((r) => setProducts(r.data.items));
    }
  }, [props.open, form]);

  const onCustomerChange = (cid: number) => {
    form.setFieldsValue({ opportunity_id: undefined, won_at: undefined });
    setOpps([]);
    if (cid) {
      client.get<Page<Opportunity>>("/opportunities", { params: { customer_id: cid, page_size: 100 } })
        .then((r) => setOpps(r.data.items))
        .catch(() => undefined);
    }
  };

  const onProductChange = (productId: number) => {
    const p = products.find((x) => x.id === productId);
    if (p) form.setFieldsValue({ contract_amount: Number(p.sale_price) || 0 });
  };

  const onOppChange = (oid: number) => {
    const o = opps.find((x) => x.id === oid);
    if (o?.won_at) {
      form.setFieldsValue({ won_at: String(o.won_at).slice(0, 10) });
    }
  };

  const contract = Form.useWatch("contract_amount", form);
  const received = Form.useWatch("received_amount", form);
  const receivable = Math.max((Number(contract) || 0) - (Number(received) || 0), 0);

  return (
    <Drawer title="新建订单（订单编号自动生成）" open={props.open} onClose={props.onClose} width="min(480px, 100%)">
      <Form
        form={form} layout="vertical"
        onFinish={async (values) => {
          try {
            const payload = {
              ...values,
              quantity: 1,
              amount_before: values.contract_amount,
              amount_after: values.contract_amount,
            };
            const { data } = await client.post("/orders", payload);
            // 合同附件：创建成功后自动上传
            if (contractFile) {
              const fd = new FormData();
              fd.append("file", contractFile);
              await client.post(`/orders/${data.id}/contract`, fd).catch(() => undefined);
            }
            message.success(`已创建，单号 ${data.order_no}`);
            form.resetFields();
            setContractFile(null);
            props.onDone();
          } catch (e) {
            message.error(errMsg(e));
          }
        }}
      >
        <Form.Item name="customer_id" label="关联客户" rules={[{ required: true, message: "请选择关联客户" }]}>
          <Select
            showSearch optionFilterProp="label" placeholder="搜索客户"
            options={customers.map((c) => ({ value: c.id, label: c.name }))}
            onChange={onCustomerChange}
          />
        </Form.Item>
        <Form.Item name="product_id" label="关联产品" rules={[{ required: true, message: "请选择产品" }]} extra="选择产品后自动带出售价作为合同总额，可调整">
          <Select
            showSearch optionFilterProp="label" placeholder="选择产品"
            options={products.map((p) => ({ value: p.id, label: `${p.code} ${p.name} · ¥${Number(p.sale_price).toLocaleString()}` }))}
            onChange={onProductChange}
          />
        </Form.Item>
        <Form.Item name="opportunity_id" label="关联商机" rules={[{ required: true, message: "请选择关联商机" }]} extra="选择后自动带出该商机的赢单日期">
          <Select
            showSearch optionFilterProp="label" placeholder="选择该客户的商机"
            options={opps.map((o) => ({ value: o.id, label: o.name }))}
            onChange={onOppChange}
          />
        </Form.Item>
        <Form.Item name="contract_amount" label="合同总额/元" rules={[...nonNegativeRule("合同总额"), { required: true, message: "必填" }]}>
          <InputNumber min={0} style={{ width: "100%" }} />
        </Form.Item>
        <Form.Item name="received_amount" label="收款金额/元" rules={[...nonNegativeRule("收款金额"), { required: true, message: "必填" }]}>
          <InputNumber min={0} style={{ width: "100%" }} />
        </Form.Item>
        <Form.Item label="待收款金额/元（自动计算）">
          <Typography.Text strong type={receivable > 0 ? "danger" : undefined}>¥{receivable.toLocaleString()}</Typography.Text>
          <Typography.Text type="secondary" style={{ marginLeft: 8, fontSize: 12 }}>= 合同总额 − 收款金额，不可手动填写</Typography.Text>
        </Form.Item>
        <Form.Item name="won_at" label="赢单日期" rules={[{ required: true, message: "请选择赢单日期" }]}>
          <Input type="date" />
        </Form.Item>
        <Form.Item label="合同附件（选填）" extra="支持 pdf / word / jpg / png 等主流格式，≤10MB；保存订单后自动上传">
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
        <Button type="primary" htmlType="submit" block>保存</Button>
      </Form>
    </Drawer>
  );
}

/** 标记支付（R20：不再选支付方式，就是一句话"钱到了"）：paid 单向门，触发自动交单。 */
function PayModal(props: { order: Order | null; onClose: () => void; onDone: () => void }) {
  const [loading, setLoading] = useState(false);
  return (
    <Modal
      title={`标记支付：${props.order?.order_no || ""}`}
      open={!!props.order} onCancel={props.onClose}
      okText="确认已收款" confirmLoading={loading}
      onOk={async () => {
        if (!props.order) return;
        setLoading(true);
        try {
          await client.post(`/orders/${props.order.id}/pay`, {});
          message.success("已标记支付");
          props.onDone();
        } catch (e) {
          message.error(errMsg(e));
        } finally {
          setLoading(false);
        }
      }}
    >
      <Typography.Text type="secondary">
        确认后订单记为「已收款」，不可回退；收款金额将按合同总额补齐。
      </Typography.Text>
    </Modal>
  );
}


/** R13 订单编辑（本人名下）：金额三口径/下单日期/备注，PATCH /orders/{id}。 */
function EditOrderModal(props: { order: Order | null; onClose: () => void; onDone: () => void }) {
  const [form] = Form.useForm();
  const o = props.order;

  useEffect(() => {
    if (o) {
      form.setFieldsValue({
        contract_amount: Number(o.contract_amount ?? o.amount_after) || 0,
        received_amount: Number(o.received_amount ?? 0) || 0,
        order_date: o.order_date,
        remark: o.remark || undefined,
      });
    }
  }, [o, form]);

  return (
    <Modal
      open={!!o} title={`编辑订单：${o?.order_no || ""}`} onCancel={props.onClose}
      okText="保存" onOk={() => form.submit()}
    >
      <Form form={form} layout="vertical" onFinish={async (values) => {
        try {
          await client.patch(`/orders/${o!.id}`, values);
          message.success("已保存");
          props.onDone();
        } catch (e) {
          message.error(errMsg(e));
        }
      }}>
        <Form.Item name="contract_amount" label="合同总额/元" rules={nonNegativeRule("合同总额")}>
          <InputNumber min={0} style={{ width: "100%" }} />
        </Form.Item>
        <Form.Item name="received_amount" label="收款金额/元" rules={nonNegativeRule("收款金额")}>
          <InputNumber min={0} style={{ width: "100%" }} />
        </Form.Item>
        <Form.Item name="order_date" label="下单日期"><Input type="date" /></Form.Item>
        <Form.Item name="remark" label="备注"><Input.TextArea rows={2} /></Form.Item>
      </Form>
    </Modal>
  );
}


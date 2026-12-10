/** 产品库（04 §2.10，P2）。admin/ops 写，全员可读。 */

import { useCallback, useEffect, useState } from "react";
import {
  Button, Drawer, Form, Input, InputNumber, message, Popover, Select, Space, Table, Tag, Typography,
} from "antd";
import { useSearchParams } from "react-router-dom";
import { client, errMsg, type Page } from "../api/client";
import type { Order, Product } from "../api/types";
import { ProductInfoModal } from "../components/ProductInfoModal";
import { useIsMobile } from "../hooks/useIsMobile";
import { useAuth } from "../stores/auth";
import { usePerms } from "../hooks/usePerms";
import { MobileCards } from "../components/MobileCards";
import { useColumnSettings } from "../components/ColumnSettings";
import { FilterBar, type FilterCond, type FilterField } from "../components/FilterBar";
import { EllipText } from "../components/EllipText";
import { LinkedDetailModal } from "./CustomerDetail";
import { nonNegativeRule } from "../utils/validators";

const PTYPE_LABEL: Record<string, string> = { standard: "标品", service: "服务", custom: "定制" };

export default function Products() {
  const [data, setData] = useState<Page<Product>>({ items: [], total: 0, page: 1, page_size: 20 });
  const [loading, setLoading] = useState(false);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [editing, setEditing] = useState<Product | null>(null);
  const [focusProduct, setFocusProduct] = useState<Product | null>(null); // R13：跨页跳入展示产品详情
  const [linkDetail, setLinkDetail] = useState<{ type: "order"; data: Order } | null>(null); // R13：订单列联动
  // R13 飞书式筛选
  const [filterConds, setFilterConds] = useState<FilterCond[]>([]);
  const FILTER_FIELDS: FilterField[] = [
    { key: "name", label: "产品名称" },
    { key: "code", label: "产品编号" },
    { key: "description", label: "功能描述" },
    { key: "ptype", label: "产品类型", type: "select", options: [{ value: "standard", label: "标品" }, { value: "service", label: "服务" }, { value: "custom", label: "定制" }] },
    { key: "status", label: "产品状态", type: "select", options: [{ value: "on_sale", label: "在售" }, { value: "off_shelf", label: "下架" }] },
    { key: "sale_price", label: "销售价格", type: "number" },
    { key: "cost_price", label: "成本价格", type: "number" },
    { key: "created_at", label: "创建日期", type: "date" },
  ];

  const [searchParams, setSearchParams] = useSearchParams();

  useEffect(() => {
    const focus = searchParams.get("focus");
    if (focus) {
      client.get<Product>(`/products/${focus}`)
        .then((r) => setFocusProduct(r.data))
        .catch((e) => message.error(errMsg(e)));
      setSearchParams({}, { replace: true });
    }
  }, [searchParams, setSearchParams]);
  const isMobile = useIsMobile();
  // R13.5 按钮显隐走权限点（产品为全局目录，无行级归属）
  const authUser = useAuth((s) => s.user);
  const { hasPerm } = usePerms(authUser?.permissions, authUser?.role, authUser?.id);
  const canCreate = hasPerm("products.create");
  const canEdit = hasPerm("products.update");

  const fetchList = useCallback(async (page = 1) => {
    setLoading(true);
    try {
      const { data } = await client.get<Page<Product>>("/products", { params: { filters: filterConds.length ? JSON.stringify(filterConds) : undefined, page, page_size: 20 } });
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

  // R13：关联订单联动——点订单编号弹订单详情
  const openOrderDetail = async (id: number) => {
    try {
      const { data } = await client.get<Order>(`/orders/${id}`);
      setLinkDetail({ type: "order", data });
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  const baseColumns = [
    {
      title: "序号", width: 64, fixed: "left" as const, align: "center" as const,
      render: (_: unknown, __: Product, i: number) => (data.page - 1) * data.page_size + i + 1,
    },
    {
      title: "产品名称", dataIndex: "name", width: 200, fixed: "left" as const, ellipsis: { showTitle: false },
      render: (v: string) => <span style={{ fontWeight: 600 }}>{v}</span>,
    },
    { title: "产品编号", dataIndex: "code", width: 110 },
    {
      title: "功能描述", dataIndex: "description", width: 240, ellipsis: { showTitle: false },
      render: (v: string | null) => (v ? <EllipText text={v} /> : <Typography.Text type="secondary">-</Typography.Text>),
    },
    {
      title: "产品类型", dataIndex: "ptype", width: 90,
      render: (v: string) => <Tag color={v === "standard" ? "geekblue" : v === "service" ? "cyan" : "purple"} style={{ marginInlineEnd: 0 }}>{PTYPE_LABEL[v] || v}</Tag>,
    },
    {
      title: "产品状态", dataIndex: "status", width: 90,
      render: (v: string) => <Tag color={v === "on_sale" ? "green" : "default"} style={{ marginInlineEnd: 0 }}>{v === "on_sale" ? "在售" : "下架"}</Tag>,
    },
    { title: "销售价格/元", dataIndex: "sale_price", width: 110, render: (v: number) => `¥${Number(v).toLocaleString()}` },
    { title: "成本价格/元", dataIndex: "cost_price", width: 110, render: (v: number) => `¥${Number(v).toLocaleString()}` },
    {
      // R13 订单列：该产品关联的订单编号（主产品+明细），点击弹订单详情，2+N 折叠
      title: "订单", dataIndex: "order_nos", width: 200,
      render: (_: unknown, r: Product) => {
        const nos = r.order_nos || [];
        if (nos.length === 0) return <Typography.Text type="secondary">-</Typography.Text>;
        const ids = r.order_ids || [];
        const tagOf = (n: string, i: number) => (
          <span key={`${n}-${i}`} className="plain-link" style={{ fontSize: 12 }} onClick={() => ids[i] && void openOrderDetail(ids[i])}>
            {n}
          </span>
        );
        const rest = nos.length - 2;
        return (
          <Space size={8} wrap>
            {nos.slice(0, 2).map(tagOf)}
            {rest > 0 && (
              <Popover trigger="click" placement="topLeft" content={<Space size={8} wrap>{nos.map(tagOf)}</Space>}>
                <span className="plain-link" style={{ fontSize: 12, color: "#86909c" }}>+{rest}</span>
              </Popover>
            )}
          </Space>
        );
      },
    },
    { title: "创建日期", dataIndex: "created_at", width: 110, render: (v: string | null) => (v || "").slice(0, 10) || "-" },
    ...(canEdit
      ? [{
          title: "操作", width: 90, align: "center" as const,
          render: (_: unknown, r: Product) => (
            <Button size="small" onClick={() => { setEditing(r); setDrawerOpen(true); }}>编辑</Button>
          ),
        }]
      : []),
  ];

  // R13 列设置（冻结/隐藏，右键表头）
  const { columns, onHeaderContextMenu, panel } = useColumnSettings("products", baseColumns);

  return (
    <div className="page">
      <div className="page-header">
        <Typography.Title level={4}>产品库</Typography.Title>
        <Space>
          {canCreate && (
            <Button type="primary" onClick={() => { setEditing(null); setDrawerOpen(true); }}>
              新建产品
            </Button>
          )}
          <FilterBar fields={FILTER_FIELDS} value={filterConds} onChange={setFilterConds} />
          {panel}
        </Space>
      </div>
      {isMobile ? (
        <MobileCards
          items={data.items}
          renderItem={(r) => (
            // R13 移动卡片 v2：整卡点击弹产品详情；编辑按钮阻止冒泡
            <div className="mc" style={{ cursor: "pointer" }} onClick={() => setFocusProduct(r)}>
              <div className="mc-head">
                <span className="mc-title">{r.name}</span>
                <Tag color={r.ptype === "standard" ? "geekblue" : r.ptype === "service" ? "cyan" : "purple"} style={{ marginInlineEnd: 0 }}>
                  {PTYPE_LABEL[r.ptype] || r.ptype}
                </Tag>
                <Tag color={r.status === "on_sale" ? "green" : "default"} style={{ marginInlineEnd: 0 }}>
                  {r.status === "on_sale" ? "在售" : "下架"}
                </Tag>
              </div>
              <div className="mc-meta">
                <span style={{ color: "#1d2129", fontWeight: 600 }}>¥{Number(r.sale_price).toLocaleString()}</span>
                <span className="mc-progress">成本 ¥{Number(r.cost_price).toLocaleString()}</span>
                <span className="mc-owner">{r.code}</span>
              </div>
              {(r.order_nos?.length ?? 0) > 0 && (
                <div className="mc-note"><b>订单</b>{r.order_nos!.join("、")}</div>
              )}
              {r.description && <div className="mc-content">{r.description}</div>}
              {canEdit && (
                <div className="mc-foot">
                  <Button size="small" onClick={(e) => { e.stopPropagation(); setEditing(r); setDrawerOpen(true); }}>编辑</Button>
                  <span className="mc-muted">点击卡片查看详情</span>
                </div>
              )}
            </div>
          )}
        />
      ) : (
        <div onContextMenu={onHeaderContextMenu}>
          <Table
            rowKey="id" loading={loading} columns={columns} dataSource={data.items}
            scroll={{ x: 1624 }}
            pagination={{
              current: data.page, pageSize: data.page_size, total: data.total,
              onChange: (p) => void fetchList(p), showSizeChanger: false,
            }}
          />
        </div>
      )}
      <LinkedDetailModal detail={linkDetail} onClose={() => setLinkDetail(null)} />
      <ProductInfoModal
        productId={focusProduct ? focusProduct.id : null}
        onClose={() => setFocusProduct(null)}
        onEdit={canEdit ? (p) => { setFocusProduct(null); setEditing(p); setDrawerOpen(true); } : undefined}
      />
      <ProductDrawer
        open={drawerOpen} editing={editing}
        onClose={() => setDrawerOpen(false)}
        onDone={() => { setDrawerOpen(false); void fetchList(1); }}
      />
    </div>
  );
}

function ProductDrawer(props: {
  open: boolean; editing: Product | null; onClose: () => void; onDone: () => void;
}) {
  const [form] = Form.useForm();
  useEffect(() => {
    if (props.open) {
      // R16 缺陷修复：新建先清空，避免上个产品的名称/单价等信息残留
      form.resetFields();
      form.setFieldsValue(props.editing || { ptype: "standard", status: "on_sale" });
    }
  }, [props.open, props.editing, form]);

  return (
    <Drawer
      title={props.editing ? "编辑产品" : "新建产品"}
      open={props.open} onClose={props.onClose} width="min(440px, 100%)"
    >
      <Form
        form={form} layout="vertical"
        onFinish={async (values) => {
          try {
            if (props.editing) {
              await client.patch(`/products/${props.editing.id}`, values);
            } else {
              await client.post("/products", values);
            }
            message.success("已保存");
            props.onDone();
          } catch (e) {
            message.error(errMsg(e));
          }
        }}
      >
        <Form.Item name="code" label="产品编号" rules={[{ required: true }]}><Input maxLength={50} showCount /></Form.Item>
        <Form.Item name="name" label="产品名称" rules={[{ required: true }]}><Input maxLength={200} showCount /></Form.Item>
        <Form.Item name="ptype" label="类型">
          <Select options={Object.entries(PTYPE_LABEL).map(([value, label]) => ({ value, label }))} />
        </Form.Item>
        <Form.Item name="status" label="状态">
          <Select options={[{ value: "on_sale", label: "上架" }, { value: "off_sale", label: "下架" }]} />
        </Form.Item>
        {/* 黑盒 PROD-01/PROD-02：去掉 min 静默归零，负数明确报错；销售价低于成本价拦截 */}
        <Space size="large" wrap>
          <Form.Item
            name="sale_price" label="销售价"
            rules={[
              ...nonNegativeRule("销售价"),
              {
                validator: (_: unknown, sale: number | null | undefined) => {
                  const cost = form.getFieldValue("cost_price");
                  if (cost != null && cost > 0 && sale != null && sale < cost) {
                    return Promise.reject(new Error("销售价不能低于成本价（价格倒挂）"));
                  }
                  return Promise.resolve();
                },
              },
            ]}
          >
            <InputNumber />
          </Form.Item>
          <Form.Item name="cost_price" label="成本价" rules={nonNegativeRule("成本价")}>
            <InputNumber />
          </Form.Item>
        </Space>
        <Form.Item
          noStyle
          shouldUpdate={(prev, cur) =>
            prev.sale_price !== cur.sale_price || prev.cost_price !== cur.cost_price
          }
        >
          {({ getFieldValue }) => {
            const sale = getFieldValue("sale_price");
            const cost = getFieldValue("cost_price");
            const inverted = cost != null && cost > 0 && sale != null && sale < cost;
            return inverted ? (
              <Typography.Text type="danger" style={{ display: "block", marginBottom: 12 }}>
                销售价低于成本价（价格倒挂），请修正后再保存
              </Typography.Text>
            ) : null;
          }}
        </Form.Item>
        <Form.Item name="description" label="功能描述"><Input.TextArea rows={3} /></Form.Item>
        <Button type="primary" htmlType="submit" block>保存</Button>
      </Form>
    </Drawer>
  );
}

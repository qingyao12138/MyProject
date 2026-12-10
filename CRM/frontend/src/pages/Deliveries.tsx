/** 交付（04 §2.8，P3）：开荒/复购分组 + 状态流转。
 * R10 Base 对齐：新增 10 段交付阶段（字典 delivery_stage，人工逐段推进）与提单/接单信息。
 */

import { useCallback, useEffect, useRef, useState } from "react";
import {
  Button, DatePicker, Input, message, Modal, Pagination, Select, Space, Table, Tabs, Tag, Typography,
} from "antd";
import dayjs from "dayjs";
import { client, errMsg, type Page } from "../api/client";
import type { Delivery, Order } from "../api/types";
import { LinkedDetailModal } from "./CustomerDetail";
import { useIsMobile } from "../hooks/useIsMobile";
import { MobileCards } from "../components/MobileCards";
import { useColumnSettings } from "../components/ColumnSettings";
import { FilterBar, type FilterCond, type FilterField } from "../components/FilterBar";
import { useAuth, useDict } from "../stores/auth";
import { usePerms } from "../hooks/usePerms";

const STATUS_MAP: Record<string, { color: string; label: string }> = {
  pending: { color: "default", label: "待交付" },
  delivering: { color: "orange", label: "交付中" },
  delivered: { color: "green", label: "已交付" },
  cancelled: { color: "red", label: "已取消" },
};

export default function Deliveries() {
  const [data, setData] = useState<Page<Delivery>>({ items: [], total: 0, page: 1, page_size: 20 });
  const [loading, setLoading] = useState(false);
  // R13.5 按钮显隐走权限点（推进阶段按行归属）
  const authUser = useAuth((s) => s.user);
  const { canRow } = usePerms(authUser?.permissions, authUser?.role, authUser?.id);
  const [category, setCategory] = useState<string | undefined>(undefined);
  const [keyword, setKeyword] = useState<string | undefined>(undefined);
  const [orderDetail, setOrderDetail] = useState<Order | null>(null); // R11：点订单号弹订单详情

  // R11：点关联订单编号 → 拉取订单全量后弹详情（弹窗不跳页）
  const openOrder = (orderId: number) => {
    client.get<Order>(`/orders/${orderId}`)
      .then((r) => setOrderDetail(r.data))
      .catch((e) => message.error(errMsg(e)));
  };
  const isMobile = useIsMobile();
  // R13 飞书式筛选
  const [filterConds, setFilterConds] = useState<FilterCond[]>([]);
  const { options: dictOptions, load } = useDict();
  useEffect(() => { void load(); }, [load]);
  const stageOptions = dictOptions("delivery_stage");
  // R14 全字段筛选（交付阶段选项来自字典 delivery_stage）
  const FILTER_FIELDS: FilterField[] = [
    { key: "delivery_no", label: "交付编号" },
    { key: "status", label: "交付状态", type: "select", options: [{ value: "pending", label: "待交付" }, { value: "delivering", label: "交付中" }, { value: "delivered", label: "已交付" }, { value: "cancelled", label: "已取消" }] },
    { key: "stage", label: "交付阶段", type: "select", options: stageOptions.map((o) => ({ value: o.value, label: o.label })) },
    { key: "category", label: "订单类型", type: "select", options: [{ value: "pioneer", label: "开荒" }, { value: "repurchase", label: "复购" }] },
    { key: "deliver_date", label: "交付日期", type: "date" },
    { key: "created_at", label: "创建日期", type: "date" },
    { key: "remark", label: "备注" },
  ];

  const fetchList = useCallback(
    async (page = 1) => {
      setLoading(true);
      try {
        const { data } = await client.get<Page<Delivery>>("/deliveries", {
          params: { filters: filterConds.length ? JSON.stringify(filterConds) : undefined, page, page_size: 20, category, keyword },
        });
        setData(data);
      } catch (e) {
        message.error(errMsg(e));
      } finally {
        setLoading(false);
      }
    },
    [category, keyword],
  );

  useEffect(() => {
    void fetchList(1);
  }, [fetchList, filterConds]);

  // R16-17：交付日期此前前端没有任何编辑入口——「完成交付」要求先有日期却无处可填（死路）。
  // 现在日期列本身可点：有 deliveries.update 权限的人直接点日期排期，清空即取消排期。
  const saveDate = async (r: Delivery, val: string | null) => {
    try {
      await client.patch(`/deliveries/${r.id}`, { deliver_date: val });
      message.success(val ? `已排期 ${val}` : "已清除交付日期");
      void fetchList(data.page);
    } catch (e) {
      message.error(errMsg(e));
    }
  };


  // 黑盒 R6 小瑕疵：确认框双击穿透会重复弹成功 toast——同单同状态 1.2s 内去重
  const lastActRef = useRef<{ key: string; at: number }>({ key: "", at: 0 });
  const setStatus = async (id: number, status: string, tip: string) => {
    const key = `${id}:${status}`;
    const now = Date.now();
    if (lastActRef.current.key === key && now - lastActRef.current.at < 1200) return;
    lastActRef.current = { key, at: now };
    try {
      await client.patch(`/deliveries/${id}`, { status });
      message.success(tip);
      void fetchList(data.page);
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  // 黑盒 BUG-102：状态流转用 Modal 确认（稳定可点，不依赖易失焦的气泡）；
  // 未排期单据完成交付会被后端拦截，确认框内直接引导先排期。
  const confirmSetStatus = (r: Delivery, status: string) => {
    const labels: Record<string, string> = {
      delivering: "开始交付", delivered: "完成交付", cancelled: "取消交付",
    };
    const needDate = status === "delivered" && !r.deliver_date;
    Modal.confirm({
      title: `确认${labels[status]} ${r.delivery_no}？`,
      content: needDate
        ? "该交付单尚未设置交付日期，无法完成交付。请先点击交付编号进入详情设置交付日期。"
        : status === "cancelled" ? "取消后不可恢复。" : `将标记为「${labels[status]}」。`,
      okText: needDate ? "知道了" : "确认",
      cancelButtonProps: { style: { display: needDate ? "none" : undefined } },
      onOk: () => (needDate ? undefined : setStatus(r.id, status, `已${labels[status]}`)),
    });
  };

  const actions = (r: Delivery) => {
    if (r.status === "delivered" || r.status === "cancelled") return <Tag>已结束</Tag>;
    if (!canRow("deliveries.advance", r.owner_id)) return <Typography.Text type="secondary">-</Typography.Text>;
    return (
      <Space>
        {r.status === "pending" && (
          <Button size="small" onClick={() => confirmSetStatus(r, "delivering")}>开始交付</Button>
        )}
        <Button size="small" type="primary" onClick={() => confirmSetStatus(r, "delivered")}>
          完成交付
        </Button>
        <Button size="small" danger onClick={() => confirmSetStatus(r, "cancelled")}>取消</Button>
      </Space>
    );
  };



  const baseColumns = [
    {
      // 黑盒 R4 BUG-2：裸 <a> 在表格内被 td 截获无法命中，改用 Button type=link（真实 button 可点）
      title: "交付编号", dataIndex: "delivery_no", width: 128,
      render: (v: string, r: Delivery) => (
        <span>{v}</span>
      ),
    },
    // 黑盒 BUG-009：交付单必须可见业务来源
    { title: "客户", dataIndex: "customer_name", width: 108, render: (v: string, r: Delivery) => v || `#${r.customer_id}` },
    {
      // R11：点订单编号弹订单详情（关联字段联动）
      title: "关联订单", dataIndex: "order_no", width: 128,
      render: (v: string, r: Delivery) => (
        <Button type="link" size="small" style={{ padding: 0 }} onClick={() => openOrder(r.order_id)}>
          {v || `#${r.order_id}`}
        </Button>
      ),
    },
    { title: "产品", dataIndex: "product_name", width: 124, ellipsis: true, render: (v: string, r: Delivery) => v || `#${r.product_id}` },
    {
      title: "类别", dataIndex: "category", width: 72,
      render: (v: string) => (
        <Tag color={v === "pioneer" ? "purple" : "cyan"}>{v === "pioneer" ? "开荒" : "复购"}</Tag>
      ),
    },
    { title: "数量", dataIndex: "quantity", width: 52 },
    {
      // R10 Base 对齐：10 段交付阶段，行内下拉直接推进（不强制顺序）
      title: "交付阶段", dataIndex: "stage", width: 140,
      render: (_: unknown, r: Delivery) => (
        <Select
          size="small" style={{ minWidth: 120 }} value={r.stage ?? "waiting"}
          options={stageOptions} disabled={r.status === "cancelled"}
          onChange={(v) =>
            client.patch(`/deliveries/${r.id}`, { stage: v })
              .then(() => { message.success(`阶段已推进：${stageOptions.find((o) => o.value === v)?.label || v}`); void fetchList(data.page); })
              .catch((e) => message.error(errMsg(e)))
          }
        />
      ),
    },
    { title: "提单人", dataIndex: "submitter_name", width: 72, render: (v: string | null, r: Delivery) => v || (r.submitter_id ? `#${r.submitter_id}` : "-") },
    { title: "交付人", dataIndex: "owner_name", width: 72, render: (v: string | null, r: Delivery) => v || `#${r.owner_id}` },
    {
      title: "接单日期", dataIndex: "accepted_at", width: 96,
      render: (v: string | null) => (v ? v.slice(0, 10) : <Tag>未接单</Tag>),
    },
    {
      title: "交付日期", dataIndex: "deliver_date", width: 150,
      render: (v: string | null, r: Delivery) =>
        canRow("deliveries.update", r.owner_id) ? (
          <DatePicker
            size="small"
            placeholder="点此排期"
            style={{ width: 130 }}
            value={v ? dayjs(v) : null}
            disabled={r.status === "delivered" || r.status === "cancelled"}
            onChange={(d) => void saveDate(r, d ? d.format("YYYY-MM-DD") : null)}
          />
        ) : (v ? v : <Tag color="red">未排期</Tag>),
    },
    {
      title: "状态", dataIndex: "status", width: 92,
      render: (v: string) => <Tag color={STATUS_MAP[v]?.color}>{STATUS_MAP[v]?.label || v}</Tag>,
    },
    {
      title: "来源", dataIndex: "is_auto", width: 72,
      render: (v: boolean) => <Tag>{v ? "自动" : "手动"}</Tag>,
    },
    { title: "备注", dataIndex: "remark", width: 120, ellipsis: true, render: (v: string | null) => v || "-" },
    { title: "操作", width: 232, fixed: "right" as const, render: (_: unknown, r: Delivery) => actions(r) },
  ];

  // R13 列设置（冻结/隐藏，右键表头）
  const { columns, onHeaderContextMenu, panel } = useColumnSettings("deliveries", baseColumns);

  return (
    <div className="page">
      <div className="page-header">
        <Typography.Title level={4}>交付</Typography.Title>
        <Space wrap>
          <Input.Search
            allowClear placeholder="交付编号" style={{ width: 160 }}
            onSearch={(v) => setKeyword(v || undefined)}
          />
          <FilterBar fields={FILTER_FIELDS} value={filterConds} onChange={setFilterConds} />
          {panel}
        </Space>
      </div>
      <Tabs
        activeKey={category || "all"}
        onChange={(k) => setCategory(k === "all" ? undefined : k)}
        items={[
          { key: "all", label: "全部" },
          { key: "pioneer", label: "开荒" },
          { key: "repurchase", label: "复购" },
        ]}
      />
      {isMobile ? (
        <>
          <MobileCards
            items={data.items}
            renderItem={(r) => (
              <div style={{ cursor: "default" }}>
                <div className="mobile-card-title">
                  {r.delivery_no}{" "}
                  <Tag color={r.category === "pioneer" ? "purple" : "cyan"}>
                    {r.category === "pioneer" ? "开荒" : "复购"}
                  </Tag>
                  <Tag color={STATUS_MAP[r.status]?.color}>{STATUS_MAP[r.status]?.label || r.status}</Tag>
                </div>
                <div className="mobile-card-line">
                  {r.customer_name || `客户#${r.customer_id}`} · {r.product_name || `产品#${r.product_id}`}
                </div>
                <div className="mobile-card-line">
                  数量 {r.quantity} · {r.deliver_date || "未排期"} · {r.is_auto ? "自动" : "手动"}
                </div>
                <div className="mc-foot">
                  <Space size={4} wrap>{actions(r)}</Space>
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
            rowKey="id" loading={loading} columns={columns} dataSource={data.items} scroll={{ x: 1660 }}
            pagination={{
              current: data.page, pageSize: data.page_size, total: data.total,
              onChange: (p) => void fetchList(p), showSizeChanger: false,
            }}
          />
        </div>
      )}
      <LinkedDetailModal detail={orderDetail ? { type: "order", data: orderDetail } : null} onClose={() => setOrderDetail(null)} />
    </div>
  );
}

/** 跟进表（R13：按 Base 参考图重排——沟通内容后接六维评级×6，进度/20 灰字公式，
 * 应对策略与下一步工作拆列，操作(转商机·橙)后接跟单人/修改日期；下次跟进移入行详情弹窗）
 * + 关联字段联动：点客户名弹客户概览，点沟通对象弹联系人详情。
 */

import { useCallback, useEffect, useState } from "react";
import { Button, Input, InputNumber, message, Modal, Pagination, Popconfirm, Form, Select, Slider, Space, Table, Tag, Tooltip, Typography } from "antd";
import { client, errMsg, type Page } from "../api/client";
import type { Activity, Contact, Customer, Delivery, Opportunity, Order } from "../api/types";
import { useAuth, useDict } from "../stores/auth";
import { usePerms } from "../hooks/usePerms";
import { useIsMobile } from "../hooks/useIsMobile";
import { MobileCards } from "../components/MobileCards";
import { DictText } from "../components/DictText";
import { LinkedDetailModal } from "./CustomerDetail";
import { ActivityFormDrawer } from "../components/ActivityFormDrawer";
import { EllipText } from "../components/EllipText";
import { NewTopicsCell, contentExtra } from "../components/NewTopicsCell";
import { RATING_TEXT } from "../components/tagMaps";
import { useColumnSettings } from "../components/ColumnSettings";
import { FilterBar, type FilterCond, type FilterField } from "../components/FilterBar";
import type { Product } from "../api/types";

type LinkDetail = { type: "customer" | "contact" | "activity" | "opp" | "order" | "delivery"; data: Customer | Contact | Activity | Opportunity | Order | Delivery } | null;

export default function Schedule() {
  const { options, load } = useDict();
  const isMobile = useIsMobile();
  // R13.5 按钮显隐走权限点（编辑/转商机按行归属）
  const authUser = useAuth((s) => s.user);
  const { hasPerm, canRow } = usePerms(authUser?.permissions, authUser?.role, authUser?.id);
  const [data, setData] = useState<Page<Activity>>({ items: [], total: 0, page: 1, page_size: 20 });
  const [loading, setLoading] = useState(false);
  const [method, setMethod] = useState<string | undefined>(undefined);
  // R13 飞书式筛选
  const [filterConds, setFilterConds] = useState<FilterCond[]>([]);
  const FILTER_FIELDS: FilterField[] = [
    { key: "subject", label: "跟进主题" },
    { key: "method", label: "跟单方式", type: "select", options: options("touch_method").map((o) => ({ value: o.value, label: o.label })) },
    { key: "content", label: "沟通内容" },
    { key: "strategy", label: "应对策略" },
    { key: "next_step", label: "下一步工作" },
    { key: "occurred_at", label: "跟单日期", type: "date" },
    { key: "next_at", label: "下次跟进时间", type: "date" },
    { key: "quality", label: "跟单质量", type: "select", options: [{ value: "A", label: "A级" }, { value: "B", label: "B级" }, { value: "C", label: "C级" }] },
    { key: "progress", label: "跟单进度", type: "number" },
    { key: "rating_urgency", label: "需求紧迫度", type: "select", options: [{ value: "A", label: "A" }, { value: "B", label: "B" }, { value: "C", label: "C" }] },
    { key: "rating_funding", label: "资金敏感度", type: "select", options: [{ value: "A", label: "A" }, { value: "B", label: "B" }, { value: "C", label: "C" }] },
    { key: "rating_decision", label: "决策精准度", type: "select", options: [{ value: "A", label: "A" }, { value: "B", label: "B" }, { value: "C", label: "C" }] },
    { key: "rating_company", label: "公司认可度", type: "select", options: [{ value: "A", label: "A" }, { value: "B", label: "B" }, { value: "C", label: "C" }] },
    { key: "rating_product", label: "产品认可度", type: "select", options: [{ value: "A", label: "A" }, { value: "B", label: "B" }, { value: "C", label: "C" }] },
    { key: "rating_personal", label: "个人认可度", type: "select", options: [{ value: "A", label: "A" }, { value: "B", label: "B" }, { value: "C", label: "C" }] },
  ];

  const [formOpen, setFormOpen] = useState(false);
  const [editTarget, setEditTarget] = useState<Activity | null>(null); // R13：跟进编辑
  const [linkDetail, setLinkDetail] = useState<LinkDetail>(null);
  const [convertTarget, setConvertTarget] = useState<Activity | null>(null); // R11：转商机（Base 跟进表操作列）

  // R13：360 退役，点客户名拉概览后弹客户详情弹窗
  const openCustomerDetail = async (id: number) => {
    try {
      const { data } = await client.get<{ customer: Customer }>(`/customers/${id}/360`);
      setLinkDetail({ type: "customer", data: data.customer });
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  useEffect(() => { void load(); }, [load]);

  const fetchList = useCallback(
    async (page = 1) => {
      setLoading(true);
      try {
        const { data } = await client.get<Page<Activity>>("/activities", {
          params: { filters: filterConds.length ? JSON.stringify(filterConds) : undefined, page, page_size: 20, method },
        });
        setData(data);
      } catch (e) {
        message.error(errMsg(e));
      } finally {
        setLoading(false);
      }
    },
    [method, filterConds],
  );

  // R14：删除跟进（录错重记场景），成功后回首页
  const deleteActivity = async (r: Activity) => {
    try {
      await client.delete(`/activities/${r.id}`);
      message.success("已删除");
      void fetchList(1);
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  useEffect(() => { void fetchList(1); }, [fetchList]);

  // R13 六维评级标签（A绿/B橙/C蓝）＋档位描述文案（Base「X级-描述」）
  const ratingTag = (field: string, v: string | null | undefined) => {
    if (!v) return <Typography.Text type="secondary">-</Typography.Text>;
    const text = RATING_TEXT[field]?.[v] ?? v;
    return (
      <Tag color={v === "A" ? "green" : v === "B" ? "orange" : "blue"} style={{ marginInlineEnd: 0 }}>{v}级-{text}</Tag>
    );
  };

  // R13 Base 跟进表列序（两张参考图合并）：跟单日期/跟单方式/沟通对象/关联客户/沟通内容/
  // 六维评级×6/跟单进度/20/跟单质量/应对策略/下一步工作/操作(转商机)/跟单人/修改日期
  const baseColumns = [
    {
      title: "序号", width: 64, fixed: "left" as const, align: "center" as const,
      render: (_: unknown, __: Activity, i: number) => (data.page - 1) * data.page_size + i + 1,
    },
    {
      title: "跟单日期", dataIndex: "occurred_at", width: 108, fixed: "left" as const,
      render: (v: string) => v?.slice(0, 10),
    },
    {
      title: "跟单方式", dataIndex: "method", width: 92,
      render: (v: string) => <DictText type="touch_method" value={v} />,
    },
    {
      // 沟通对象：与客户表「联系人」列同款姓名胶囊（contact-pill），+N 折叠同款小胶囊
      title: "沟通对象", dataIndex: "contact_names", width: 168,
      render: (names: string[] | null, r: Activity) => {
        const ids = r.contact_ids || [];
        if (!names?.length) return <Typography.Text type="secondary">-</Typography.Text>;
        const show = names.slice(0, 2);
        const rest = names.length - show.length;
        return (
          <Space size={4} wrap onClick={(e) => e.stopPropagation()}>
            {show.map((n, i) => (
              <span
                key={i}
                className="contact-pill"
                onClick={(e) => {
                  if (!ids[i]) return;
                  e.stopPropagation();
                  const contact = { id: ids[i], customer_id: r.customer_id!, name: n, phone: null, wechat: null, title: null, role: null, is_primary: false } as Contact;
                  setLinkDetail({ type: "contact", data: contact });
                }}
              >
                {n}
              </span>
            ))}
            {rest > 0 && <span className="contact-more">+{rest}</span>}
          </Space>
        );
      },
    },
    {
      // 关联字段联动：点客户名 → 客户概览弹窗（plain-link 蓝色可点样式）
      title: "关联客户", dataIndex: "customer_name", width: 170,
      render: (v: string, r: Activity) => (
        <span className="plain-link" onClick={(e) => { e.stopPropagation(); void openCustomerDetail(r.customer_id!); }}>
          {v || `客户#${r.customer_id}`}
        </span>
      ),
    },
    {
      // R16 沟通内容只显示「本轮新增」话题（上一轮出现过的后端已剔除），列尾附累计讨论进度 N/20；
      // 旧记录无 checklist 时回退自由文本截断
      title: (
        <Tooltip title="只显示本轮新聊的话题（上一轮已聊过的不再重复），列尾为累计讨论进度">
          <span>沟通内容</span>
        </Tooltip>
      ),
      dataIndex: "checklist", width: 420,
      render: (_: string[] | null, r: Activity) => <NewTopicsCell row={r} />,
    },
    { title: "需求紧迫度", dataIndex: "rating_urgency", width: 136, render: (v: string | null) => ratingTag("rating_urgency", v) },
    { title: "资金敏感度", dataIndex: "rating_funding", width: 136, render: (v: string | null) => ratingTag("rating_funding", v) },
    { title: "决策精准度", dataIndex: "rating_decision", width: 136, render: (v: string | null) => ratingTag("rating_decision", v) },
    { title: "公司认可度", dataIndex: "rating_company", width: 140, render: (v: string | null) => ratingTag("rating_company", v) },
    { title: "产品认可度", dataIndex: "rating_product", width: 136, render: (v: string | null) => ratingTag("rating_product", v) },
    { title: "个人认可度", dataIndex: "rating_personal", width: 142, render: (v: string | null) => ratingTag("rating_personal", v) },
    {
      // R13：跟单进度=沟通内容勾选数（派生展示）
      title: "跟单进度/20", dataIndex: "progress", width: 100, align: "center" as const,
      render: (v: number | null) => <Typography.Text type="secondary">{v ?? 0}/20</Typography.Text>,
    },
    {
      // R13：跟单质量=六维计数规则派生（A绿/B橙/C蓝）
      title: "跟单质量", dataIndex: "quality", width: 90,
      render: (v: string | null) =>
        v ? (
          <Tag color={v === "A" ? "green" : v === "B" ? "orange" : "blue"} style={{ marginInlineEnd: 0 }}>{v}级</Tag>
        ) : (
          <Typography.Text type="secondary">-</Typography.Text>
        ),
    },
    {
      title: "应对策略", dataIndex: "strategy", width: 200, ellipsis: { showTitle: false },
      render: (v: string | null) => (v ? <EllipText text={v} /> : <Typography.Text type="secondary">-</Typography.Text>),
    },
    {
      title: "下一步工作", dataIndex: "next_step", width: 200, ellipsis: { showTitle: false },
      render: (v: string | null) => (v ? <EllipText text={v} /> : <Typography.Text type="secondary">-</Typography.Text>),
    },
    {
      // R13：本人名下跟进可编辑；转商机打开预填客户的新增商机表单；R14 补删除按钮（activities.delete）
      title: "操作", width: 200, align: "center" as const,
      render: (_: unknown, r: Activity) => (
        <Space size={4}>
          {canRow("activities.update", r.owner_id) && <Button size="small" onClick={(e) => { e.stopPropagation(); setEditTarget(r); }}>编辑</Button>}
          {canRow("activities.to_business", r.owner_id) && (
            <Button
              size="small"
              style={{ background: "#fa8c16", borderColor: "#fa8c16", color: "#fff" }}
              onClick={(e) => { e.stopPropagation(); setConvertTarget(r); }}
            >
              转商机
            </Button>
          )}
          {canRow("activities.delete", r.owner_id) && (
            <Popconfirm title="删除这条跟进记录？" onConfirm={() => void deleteActivity(r)}>
              <Button size="small" danger onClick={(e) => e.stopPropagation()}>删除</Button>
            </Popconfirm>
          )}
        </Space>
      ),
    },
    {
      title: "跟单人", dataIndex: "owner_name", width: 90,
      render: (v: string | null, r: Activity) => v || `用户#${r.owner_id}`,
    },
    {
      title: "修改日期", dataIndex: "updated_at", width: 110,
      render: (v: string | null, r: Activity) => (v || r.created_at || "")?.slice(0, 10),
    },
  ];

  // R13 列设置（冻结/隐藏，右键表头）——跟进表
  const { columns, onHeaderContextMenu, panel } = useColumnSettings("schedule", baseColumns);

  return (
    <div className="page">
      <div className="page-header">
        <Typography.Title level={4}>跟进表</Typography.Title>
        <Space>
          <Select
            allowClear placeholder="跟单方式" style={{ width: 120 }}
            options={options("touch_method")}
            onChange={(v) => setMethod(v)}
          />
          {hasPerm("activities.create") && <Button type="primary" onClick={() => setFormOpen(true)}>记跟进</Button>}
          <FilterBar fields={FILTER_FIELDS} value={filterConds} onChange={setFilterConds} />
          {panel}
        </Space>
      </div>
      {isMobile ? (
        <>
          <MobileCards
            items={data.items}
            renderItem={(r) => {
              // R13 移动卡片 v2：结构化信息卡——头部客户+质量+日期，元信息行方式/对象/进度/跟单人，
              // 内容两行截断，六维已评胶囊（维度+档位文案），策略/下一步便签，底部转商机+修改日期
              const dims: [string, string][] = ([
                ["紧迫", "rating_urgency"], ["资金", "rating_funding"], ["决策", "rating_decision"],
                ["公司", "rating_company"], ["产品", "rating_product"], ["个人", "rating_personal"],
              ] as [string, string][]).filter(([, f]) => (r as unknown as Record<string, unknown>)[f]) as [string, string][];
              const contacts = r.contact_names || [];
              return (
                <div className="mc" onClick={() => setLinkDetail({ type: "activity", data: r })} style={{ cursor: "pointer" }}>
                  <div className="mc-head">
                    <span
                      className="mc-title plain-link"
                      onClick={(e) => { e.stopPropagation(); void openCustomerDetail(r.customer_id!); }}
                    >
                      {r.customer_name || `客户#${r.customer_id}`}
                    </span>
                    <span className="mc-date">{r.occurred_at?.slice(0, 10)}</span>
                  </div>
                  <div className="mc-meta">
                    <Tag style={{ marginInlineEnd: 0 }}><DictText type="touch_method" value={r.method} /></Tag>
                    {contacts.slice(0, 3).map((n, i) => (
                      <span
                        key={i}
                        className="contact-pill"
                        style={{ fontSize: 12, lineHeight: "18px", padding: "0 8px" }}
                        onClick={(e) => {
                          const id = (r.contact_ids || [])[i];
                          if (!id) return;
                          e.stopPropagation();
                          setLinkDetail({ type: "contact", data: { id, customer_id: r.customer_id, name: n, phone: null, wechat: null, title: null, role: null, is_primary: false } as Contact });
                        }}
                      >
                        {n}
                      </span>
                    ))}
                    {contacts.length > 3 && <span className="contact-more" style={{ fontSize: 12, lineHeight: "18px", padding: "0 8px" }}>+{contacts.length - 3}</span>}
                    {r.owner_name && <span className="mc-owner">{r.owner_name}</span>}
                  </div>
                  {(() => {
                    // R16：卡片只显示本轮新增话题，末尾带累计进度（卡片宽度足够，全部平铺）
                    const list = Array.isArray(r.new_topics) ? r.new_topics : r.checklist || [];
                    if (list.length === 0) return null;
                    return (
                      <div>
                        <NewTopicsCell row={r} />
                      </div>
                    );
                  })()}
                  {(() => {
                    // content 为补充说明时才显示（后端会把空 content 填成话题拼接文本，避免重复）
                    const extra = contentExtra(r);
                    return extra ? <div className="mc-content">{extra}</div> : null;
                  })()}
                  {dims.length > 0 && (
                    <div className="mc-dims">
                      {dims.map(([label, f]) => {
                        const v = (r as unknown as Record<string, string>)[f];
                        return <span key={f} className={`mc-dim ${v.toLowerCase()}`}>{label}·{RATING_TEXT[f]?.[v] ?? v}</span>;
                      })}
                    </div>
                  )}
                  {r.next_step && <div className="mc-note"><b>下一步</b>{r.next_step}</div>}
                  {r.strategy && <div className="mc-note"><b>策略</b>{r.strategy}</div>}
                  <div className="mc-foot">
                    <Space size={4}>
                      {canRow("activities.update", r.owner_id) && (
                        <Button size="small" onClick={(e) => { e.stopPropagation(); setEditTarget(r); }}>编辑</Button>
                      )}
                      {canRow("activities.to_business", r.owner_id) && (
                        <Button
                          size="small" style={{ background: "#fa8c16", borderColor: "#fa8c16", color: "#fff" }}
                          onClick={(e) => { e.stopPropagation(); setConvertTarget(r); }}
                        >
                          转商机
                        </Button>
                      )}
                      {canRow("activities.delete", r.owner_id) && (
                        <Popconfirm title="删除这条跟进记录？" onConfirm={() => void deleteActivity(r)}>
                          <Button size="small" danger onClick={(e) => e.stopPropagation()}>删除</Button>
                        </Popconfirm>
                      )}
                    </Space>
                    <span className="mc-muted">修改 {(r.updated_at || r.created_at || "").slice(0, 10)}</span>
                  </div>
                </div>
              );
            }}
          />
          <Pagination
            size="small" align="center" style={{ marginTop: 12 }}
            current={data.page} pageSize={data.page_size} total={data.total}
            onChange={(p) => void fetchList(p)}
          />
        </>
      ) : (
        <div onContextMenu={onHeaderContextMenu}>
          <Table
            rowKey="id" loading={loading} columns={columns} dataSource={data.items}
            size="middle" scroll={{ x: 2710 }}
            pagination={{
              current: data.page, pageSize: data.page_size, total: data.total,
              onChange: (p) => void fetchList(p), showSizeChanger: false,
              showTotal: (t) => `共 ${t} 条跟进`,
            }}
          />
        </div>
      )}
      <ActivityFormDrawer
        open={formOpen}
        onClose={() => setFormOpen(false)}
        onDone={() => { setFormOpen(false); void fetchList(1); }}
      />
      <ActivityFormDrawer
        open={!!editTarget}
        activity={editTarget}
        onClose={() => setEditTarget(null)}
        onDone={() => { setEditTarget(null); void fetchList(data.page); }}
      />
      <LinkedDetailModal detail={linkDetail} onClose={() => setLinkDetail(null)} />
      <ConvertOppModal
        activity={convertTarget}
        onClose={() => setConvertTarget(null)}
        onDone={() => { setConvertTarget(null); message.success("已转商机，可在商机库查看"); }}
      />
    </div>
  );
}


/** R11：转商机弹窗（Base 跟进表操作列语义）——预填客户，补金额/意向产品后创建商机。 */
function ConvertOppModal(props: { activity: Activity | null; onClose: () => void; onDone: () => void }) {
  const [form] = Form.useForm();
  const { load } = useDict();
  const [products, setProducts] = useState<Product[]>([]);
  const [customers, setCustomers] = useState<Customer[]>([]);
  const a = props.activity;

  useEffect(() => {
    if (a) {
      void load();
      // R13：转商机表单与新建商机同构——关联客户系统带入但可改
      form.setFieldsValue({ customer_id: a.customer_id ?? undefined, win_rate: 20 });
      client.get<{ items: Product[] }>("/products", { params: { page_size: 100, status: "on_sale" } })
        .then((r) => setProducts(r.data.items))
        .catch(() => undefined);
      client.get<{ items: Customer[] }>("/customers", { params: { page_size: 100 } })
        .then((r) => setCustomers(r.data.items))
        .catch(() => undefined);
    }
  }, [a, form, load]);

  return (
    <Modal
      open={!!a} title={`转商机：${a?.customer_name || ""}`} onCancel={props.onClose}
      okText="创建商机" onOk={form.submit}
    >
      <Form form={form} layout="vertical" onFinish={async (values) => {
        try {
          await client.post("/opportunities", values);
          props.onDone();
        } catch (e) {
          message.error(errMsg(e));
        }
      }}>
        <Form.Item name="customer_id" label="关联客户（系统带入，可更改）" rules={[{ required: true, message: "请选择关联客户" }]}>
          <Select
            showSearch optionFilterProp="label" placeholder="搜索并选择客户"
            options={customers.map((c) => ({ value: c.id, label: c.name }))}
          />
        </Form.Item>
        <Form.Item name="amount" label="商机金额/元" rules={[{ required: true, message: "必填" }]}>
          <InputNumber min={0} style={{ width: "100%" }} />
        </Form.Item>
        <Form.Item name="product_ids" label="商机类型（关联产品，可多选）" rules={[{ required: true, message: "请选择商机类型" }]}>
          <Select
            mode="multiple" allowClear showSearch optionFilterProp="label"
            options={products.map((p) => ({ value: p.id, label: `${p.code} ${p.name}` }))}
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
        <Form.Item name="win_rate" label="赢率预测（%）" rules={[{ required: true, message: "请拖动选择赢率" }]}>
          <Slider min={0} max={100} step={1} marks={{ 0: "0%", 25: "25%", 50: "50%", 75: "75%", 100: "100%" }} />
        </Form.Item>
        <Form.Item name="expected_date" label="预计成交日期" rules={[{ required: true, message: "请选择预计成交日期" }]}>
          <Input type="date" />
        </Form.Item>
        <Form.Item name="actual_amount" label="实际成交金额/元（选填）">
          <InputNumber min={0} style={{ width: "100%" }} />
        </Form.Item>
        <Form.Item name="actual_date" label="实际成交日期（选填）">
          <Input type="date" />
        </Form.Item>
      </Form>
    </Modal>
  );
}

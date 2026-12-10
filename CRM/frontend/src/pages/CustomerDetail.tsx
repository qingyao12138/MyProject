/** 客户联动弹窗集（R13 全平铺定稿：Customer360Drawer 退役）。
 * 客户信息全部平铺进客户列表列；原 360 内的操作拆为行内按钮对应的弹窗载体：
 * - LinkedDetailModal：六分支联动详情（customer/contact/activity/opp/order/delivery），标题=记录名
 * - EditCustomerModal / TransferModal：编辑、转移（居中弹窗）
 * - ContactManageModal + ContactDrawer：客户名下联系人管理（新建/编辑/删除）
 */

import { useEffect, useState } from "react";
import {
  Button, Form, Input, message, Modal, Select, Space, Table, Tag, Typography,
} from "antd";
import { client, errMsg } from "../api/client";
import type { Activity, Contact, Customer, Delivery, Opportunity, Order, User } from "../api/types";
import { useDict } from "../stores/auth";
import { DictText } from "../components/DictText";
import { contentExtra } from "../components/NewTopicsCell";
import {
  CHECKLIST_COLOR, CUSTOMER_STATUS, DELIVERY_CATEGORY, DELIVERY_STATUS, meta, OPP_STATUS, RATING_TEXT,
} from "../components/tagMaps";
import { phoneRule } from "../utils/validators";
import { InfoTable } from "../components/InfoTable";
import type { ReactNode } from "react";

export type LinkDetail =
  | { type: "customer" | "contact" | "activity" | "opp" | "order" | "delivery"; data: Customer | Contact | Activity | Opportunity | Order | Delivery }
  | null;

export function LinkedDetailModal(props: { detail: LinkDetail; onClose: () => void; hideSource?: boolean }) {
  const d = props.detail;
  if (!d) return <Modal open={false} onCancel={props.onClose} footer={null} />;
  const titles = { customer: "客户详情", contact: "联系人详情", activity: "跟进详情", opp: "商机详情", order: "订单详情", delivery: "交付详情" };
  let body: ReactNode = null;

  if (d.type === "customer") {
    const r = d.data as Customer;
    body = (
      <InfoTable rows={[
          ["状态", <><Tag color={meta(CUSTOMER_STATUS, r.status).color}>{meta(CUSTOMER_STATUS, r.status).label}</Tag></>],
          ["客户来源", <><DictText type="customer_source" value={r.source} /></>],
          ["所属行业", <><DictText type="industry" value={r.industry} /></>],
          ["主营业务", <>{r.main_business || "-"}</>],
          ["面向群体", <>{r.target_group || "-"}</>],
          ["经营地址", <>{r.address || "暂无"}</>],
          ["官方网址", <>{r.website ? <Typography.Link href={r.website.startsWith("http") ? r.website : `https://${r.website}`} target="_blank">{r.website}</Typography.Link> : "暂无"}</>],
          ["客户方特征", <>{(r.profile_tags?.length ?? 0) > 0 ? ( <Space size={[4, 4]} wrap> {r.profile_tags!.map((t) => <DictText key={t} type="customer_profile" value={t} />)} </Space> ) : "暂无"}</>],
          ["拓单人", <>{r.owner_name || `#${r.owner_id}`}</>],
          ["拓单日期", <>{(r.created_at || "").slice(0, 10) || "-"}</>],
          ["修改人", <>{r.updated_by_name || "-"}</>],
          ["修改日期", <>{(r.updated_at || "").slice(0, 16).replace("T", " ") || "-"}</>],
          ["备注", <>{r.remark || "暂无"}</>],
        ]} />
    );
  } else if (d.type === "contact") {
    const r = d.data as Contact;
    const custNames = Object.values(r.customer_names || {});
    body = (
      <InfoTable rows={[
          ["姓名", <>{r.is_primary ? `⭐ ${r.name}（主联系人）` : r.name}</>],
          ["身份", <><DictText type="contact_role" value={r.role} /></>],
          ["部门", <><DictText type="contact_dept" value={r.dept} /></>],
          ["职务", <>{r.title || "-"}</>],
          ["手机", <>{r.phone || "-"}</>],
          ["微信", <>{r.wechat || "-"}</>],
          ["性别", <>{r.gender === "M" ? "男" : r.gender === "F" ? "女" : "-"}</>],
          ["联系人特征", <>{(r.profile_tags?.length ?? 0) > 0 ? ( <Space size={[4, 4]} wrap> {r.profile_tags!.map((t) => <DictText key={t} type="contact_profile" value={t} />)} </Space> ) : "-"}</>],
          ["关联客户", <>{custNames.length > 0 ? ( <Space size={[4, 4]} wrap> {custNames.map((n) => <Tag key={n}>{n}</Tag>)} {(r.extra_customer_ids?.length ?? 0) > 0 && <Tag color="blue">含辅助归属</Tag>} </Space> ) : `#${r.customer_id}`} </>],
          ["备注", <>{r.remark || "-"}</>],
          ["创建人", <>{(r as never as { created_by_name?: string | null }).created_by_name || "-"}</>],
          ["创建日期", <>{(r.created_at || "").slice(0, 10) || "-"} </>],
          ["修改日期", <>{(r.updated_at || "").slice(0, 10) || "-"} </>],
        ]} />
    );
  } else if (d.type === "activity") {
    const r = d.data as Activity;
    const a = r as unknown as { content?: string | null; quality?: string | null; next_step?: string | null };
    const dims = [
      ["rating_urgency", "需求紧迫度"], ["rating_funding", "资金敏感度"], ["rating_decision", "决策精准度"],
      ["rating_company", "公司认可度"], ["rating_product", "产品认可度"], ["rating_personal", "个人认可度"],
    ] as const;
    const dimColor = (v: string) => (v === "A" ? "#1c7c3c" : v === "B" ? "#b26a00" : "#2a66d8");
    body = (
      <div style={{ display: "flex", flexDirection: "column", gap: 12 }}>
        {/* 头部信息条：客户 · 日期 · 方式 */}
        <div style={{ display: "flex", alignItems: "center", gap: 8, flexWrap: "wrap", paddingBottom: 10, borderBottom: "1px solid #f0f0f0" }}>
          <Typography.Text strong>{r.customer_name || `客户#${r.customer_id}`}</Typography.Text>
          <Tag color="blue" style={{ marginInlineEnd: 0 }}><DictText type="touch_method" value={r.method} /></Tag>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>{r.occurred_at?.slice(0, 16).replace("T", " ")}</Typography.Text>
        </div>

        {/* 沟通对象 */}
        {(r.contact_names?.length ?? 0) > 0 && (
          <div>
            <Typography.Text type="secondary" style={{ fontSize: 12 }}>沟通对象</Typography.Text>
            <div style={{ marginTop: 4 }}>
              <Space size={4} wrap>
                {r.contact_names!.map((n, i) => <Tag key={i} style={{ marginInlineEnd: 0 }}>{n}</Tag>)}
              </Space>
            </div>
          </div>
        )}

        {/* 沟通内容：R16 用户要求详情页「全部展示」——所有已聊话题全量平铺（不折叠），
            标题标注本轮新增数与累计讨论进度；补充说明另起一行（与话题拼接重复时不重复显示） */}
        <div>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            沟通内容{(() => {
              const list = Array.isArray(r.new_topics) ? r.new_topics : r.checklist || [];
              const total = r.progress ?? (r.checklist?.length ?? 0);
              return list.length > 0 ? `（本轮新增 ${list.length} 项 · 讨论进度 ${total}/20）` : `（讨论进度 ${total}/20）`;
            })()}
          </Typography.Text>
          <div style={{ marginTop: 4 }}>
            {(r.checklist?.length ?? 0) > 0 ? (
              <Space size={[4, 6]} wrap>
                {r.checklist!.map((t) => (
                  <Tag key={t} color={CHECKLIST_COLOR[t]} style={{ marginInlineEnd: 0 }}>
                    <DictText type="comm_checklist" value={t} />
                  </Tag>
                ))}
              </Space>
            ) : (
              <Typography.Text type="secondary">-</Typography.Text>
            )}
            {(() => {
              const extra = contentExtra(r);
              return extra ? (
                <div style={{ marginTop: 6, fontSize: 13, color: "#4e5969", lineHeight: 1.6 }}>{extra}</div>
              ) : null;
            })()}
          </div>
        </div>

        {/* 六维评级：两列紧凑网格 */}
        <div>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>六维评级</Typography.Text>
          <div style={{ display: "grid", gridTemplateColumns: "repeat(2, minmax(0, 1fr))", gap: "6px 12px", marginTop: 6, background: "#f7f8fa", borderRadius: 8, padding: "10px 12px" }}>
            {dims.map(([k, label]) => {
              const v = (r as unknown as Record<string, string | null>)[k];
              return (
                <div key={k} style={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: 8 }}>
                  <Typography.Text type="secondary" style={{ fontSize: 12 }}>{label}</Typography.Text>
                  {v ? (
                    <Typography.Text strong style={{ fontSize: 12, color: dimColor(v) }}>{v}级·{RATING_TEXT[k]?.[v] ?? ""}</Typography.Text>
                  ) : (
                    <Typography.Text type="secondary" style={{ fontSize: 12 }}>未评</Typography.Text>
                  )}
                </div>
              );
            })}
          </div>
        </div>

        {/* 应对策略 / 下一步：便签块 */}
        {r.strategy && (
          <div style={{ background: "#f7f8fa", borderRadius: 8, padding: "8px 12px", fontSize: 13, lineHeight: 1.6 }}>
            <Typography.Text type="secondary" style={{ fontSize: 12, marginRight: 8 }}>应对策略</Typography.Text>
            {r.strategy}
          </div>
        )}
        {a.next_step && (
          <div style={{ background: "#f7f8fa", borderRadius: 8, padding: "8px 12px", fontSize: 13, lineHeight: 1.6 }}>
            <Typography.Text type="secondary" style={{ fontSize: 12, marginRight: 8 }}>下一步工作</Typography.Text>
            {a.next_step}
          </div>
        )}

        {/* 底部状态条：进度 / 质量 / 下次跟进 */}
        <div style={{ display: "flex", gap: 20, flexWrap: "wrap", paddingTop: 10, borderTop: "1px solid #f0f0f0", fontSize: 12 }}>
          <span>
            <Typography.Text type="secondary">跟单进度 </Typography.Text>
            <Typography.Text strong>{r.progress ?? 0}/20</Typography.Text>
          </span>
          <span>
            <Typography.Text type="secondary">跟单质量 </Typography.Text>
            {a.quality
              ? <Typography.Text strong style={{ color: dimColor(a.quality) }}>{a.quality}级</Typography.Text>
              : <Typography.Text type="secondary">未评</Typography.Text>}
          </span>
          <span>
            <Typography.Text type="secondary">下次跟进 </Typography.Text>
            {r.next_at ? <Typography.Text strong>{r.next_at.slice(0, 10)}</Typography.Text> : <Typography.Text type="secondary">未预约</Typography.Text>}
          </span>
          {r.owner_name && (
            <span>
              <Typography.Text type="secondary">跟进人 </Typography.Text>
              <Typography.Text strong>{r.owner_name}</Typography.Text>
            </span>
          )}
        </div>
      </div>
    );
} else if (d.type === "opp") {
    const r = d.data as Opportunity;
    body = (
      <InfoTable rows={[
          ["商机名称", <>{r.name}</>],
          ["阶段", <><DictText type="opp_stage" value={r.stage} /></>],
          ["状态", <><Tag color={meta(OPP_STATUS, r.status).color}>{meta(OPP_STATUS, r.status).label}</Tag></>],
          ["金额", <>¥{Number(r.amount).toLocaleString()}</>],
          ["赢率预测", <>{r.win_rate != null ? `${r.win_rate}%` : "-"}</>],
          ["意向产品（商机类型）", <>{(r.product_names?.length ?? 0) > 0 ? r.product_names!.join("、") : "-"}</>],
          ["预计成交日", <>{r.expected_date || "-"}</>],
          ["下一步", <>{r.next_action || "-"}</>],
          ["丢单分析", <>{r.lost_reason}</>],
        ]} />
    );
  } else if (d.type === "order") {
    const r = d.data as Order;
    body = (
      <InfoTable rows={[
          ["订单号", <>{r.order_no}</>],
          ["产品明细", <>{(r.products?.length ?? 0) > 0 ? ( <Space size={[4, 4]} wrap> {r.products!.map((p, i) => ( <Tag key={i}>{p.product_name || `#${p.product_id}`} × {p.quantity}{p.price != null ? ` @¥${Number(p.price).toLocaleString()}` : ""}</Tag> ))} </Space> ) : (r.product_name || `#${r.product_id}`)}</>],
          ["合同/收款/待收", <>¥{Number(r.contract_amount ?? r.amount_after).toLocaleString()} / ¥{Number(r.received_amount ?? 0).toLocaleString()} /{" "} <Typography.Text type={(r.receivable ?? 0) > 0 ? "danger" : undefined}>¥{Number(r.receivable ?? 0).toLocaleString()}</Typography.Text></>],
          ["收款", <>{r.pay_status === "paid" ? <Tag color="green">已收款</Tag> : <Tag>未收款</Tag>}</>],
          ["订单日期", <>{r.order_date}{r.paid_at ? `（收款于 ${r.paid_at.slice(0, 10)}）` : ""}</>],
        ]} />
    );
  } else {
    const r = d.data as Delivery;
    body = (
      <InfoTable rows={[
          ["交付编号", <>{r.delivery_no}</>],
          ["类别", <><Tag color={meta(DELIVERY_CATEGORY, r.category).color}>{meta(DELIVERY_CATEGORY, r.category).label}</Tag></>],
          ["状态", <><Tag color={meta(DELIVERY_STATUS, r.status).color}>{meta(DELIVERY_STATUS, r.status).label}</Tag></>],
          ["交付阶段（10 段）", <>{r.stage_label || r.stage || "-"}</>],
          ["提单日期", <>{(r.submit_at || "").slice(0, 10) || "-"}</>],
          ["接单日期", <>{(r.accepted_at || "").slice(0, 10) || "未接单"}</>],
          ["来源", <>{r.is_auto ? "自动交单" : "手动"}</>],
        ]} />
    );
  }

  const titleText =
    d.type === "customer" ? (d.data as Customer).name
    : d.type === "contact" ? (d.data as Contact).name
    : titles[d.type];
  const sourceLabel =
    d.type === "opp" ? "商机库" : d.type === "activity" ? "跟进表" : d.type === "contact" ? "联系人表" : d.type === "order" ? "订单表" : d.type === "delivery" ? "交付表" : "客户表";

  return (
    <Modal
      open title={titleText}
      footer={null} onCancel={props.onClose} width="min(560px, 100%)"
    >
      {props.hideSource ? null : (
        <Typography.Paragraph type="secondary" style={{ marginBottom: 8 }}>
          来自「{sourceLabel}」联动展示
        </Typography.Paragraph>
      )}
      {body}
    </Modal>
  );
}

/** 黑盒 CUST-02：客户编辑（R13 由抽屉改居中弹窗），覆盖全部可维护字段。 */
export function EditCustomerModal(props: {
  open: boolean;
  customer: Customer | null;
  onClose: () => void;
  onDone: () => void;
}) {
  const [form] = Form.useForm();
  const { options, load } = useDict();

  useEffect(() => {
    if (props.open && props.customer) {
      void load();
      form.setFieldsValue({
        name: props.customer.name,
        customer_type: props.customer.customer_type,
        industry: props.customer.industry,
        source: props.customer.source,
        address: props.customer.address,
        website: props.customer.website,
        main_business: props.customer.main_business,
        target_group: props.customer.target_group,
        profile_tags: props.customer.profile_tags ?? [],
        remark: props.customer.remark,
      });
    }
  }, [props.open, props.customer, form, load]);

  return (
    <Modal
      title="编辑客户" open={props.open && !!props.customer} onCancel={props.onClose}
      footer={null} width="min(640px, 100%)" destroyOnClose
    >
      <Form
        form={form} layout="vertical"
        onFinish={async (values) => {
          try {
            await client.patch(`/customers/${props.customer!.id}`, values);
            message.success("已保存");
            props.onDone();
          } catch (e) {
            message.error(errMsg(e));
          }
        }}
      >
        <Form.Item name="name" label="客户名称" rules={[{ required: true, message: "请填写客户名称" }]}>
          <Input />
        </Form.Item>
        <Space size="large" wrap>
          <Form.Item name="customer_type" label="客户类型">
            <Select style={{ width: 120 }} options={[{ value: "company", label: "公司" }, { value: "personal", label: "个人" }]} />
          </Form.Item>
          <Form.Item name="industry" label="所属行业" rules={[{ required: true, message: "必填" }]}>
            <Select allowClear showSearch optionFilterProp="label" style={{ width: 180 }} options={options("industry")} />
          </Form.Item>
          <Form.Item name="source" label="客户来源" rules={[{ required: true, message: "必填" }]}>
            <Select allowClear showSearch optionFilterProp="label" style={{ width: 180 }} options={options("customer_source")} />
          </Form.Item>
        </Space>
        <Form.Item name="address" label="经营地址"><Input /></Form.Item>
        <Form.Item name="website" label="官方网址（选填）" rules={[{ type: "url", message: "请输入合法网址或留空" }]}>
          <Input placeholder="留空则显示「暂无」" />
        </Form.Item>
        <Form.Item name="main_business" label="主营业务" rules={[{ required: true, message: "必填" }]}><Input placeholder="如：AI 营销服务" /></Form.Item>
        <Form.Item name="target_group" label="面向群体"><Input placeholder="如：中小企业主" /></Form.Item>
        <Form.Item
          name="profile_tags" label="客户方特征（画像 7 维 20 项）"
          extra="选项前缀即维度：1 行业地位 / 2 发展态势 / 3 竞争优势 / 4 资产模式 / 5 信用口碑 / 6 决策风格 / 7 采购模式 / 8 服务特征 / 9 合作特征"
        >
          <Select
            mode="multiple" allowClear showSearch optionFilterProp="label"
            options={options("customer_profile")}
          />
        </Form.Item>
        <Form.Item name="remark" label="备注"><Input.TextArea rows={3} /></Form.Item>
        <Button type="primary" htmlType="submit" block>保存</Button>
      </Form>
    </Modal>
  );
}

/** 联系人表单（R13 导出复用）：新建/编辑客户名下联系人。 */
export function ContactDrawer(props: {
  open: boolean;
  customerId?: number | null; // R13：传入则锁定关联客户；否则表单内选择（联系人表独立新建）
  editing: Contact | null;
  onClose: () => void;
  onDone: () => void;
}) {
  const [form] = Form.useForm();
  const { options, load } = useDict();
  const [allCustomers, setAllCustomers] = useState<Customer[]>([]);
  useEffect(() => {
    if (props.open) {
      void load();
      // R16 缺陷修复：setFieldsValue 只合并不清空——新建时必须先 resetFields，
      // 否则会残留上一位联系人的姓名/手机/微信/画像等信息（客户页「联系人管理」→「新建联系人」复现）
      form.resetFields();
      form.setFieldsValue({
        ...(props.editing ?? {}),
        customer_id: props.editing?.customer_id ?? props.customerId ?? undefined,
      });
      client.get<{ items: Customer[] }>("/customers", { params: { page_size: 100 } })
        .then((r) => setAllCustomers(r.data.items))
        .catch(() => undefined);
    }
  }, [props.open, props.editing, form, load]);

  return (
    <Modal
      title={props.editing ? "编辑联系人" : "新建联系人"}
      open={props.open}
      onCancel={props.onClose}
      footer={null}
      width="min(480px, 100%)"
    >
      <Form
        form={form}
        layout="vertical"
        onFinish={async (values) => {
          try {
            const custId = props.customerId ?? values.customer_id;
            if (!custId) return message.warning("请选择关联客户");
            if (props.editing) {
              const { customer_id: _c, ...body } = values;
              await client.patch(`/customers/${custId}/contacts/${props.editing.id}`, body);
            } else if (props.customerId) {
              const { customer_id: _c, ...body } = values;
              await client.post(`/customers/${props.customerId}/contacts`, body);
            } else {
              await client.post("/contacts", values);
            }
            message.success("已保存");
            form.resetFields();
            props.onDone();
          } catch (e) {
            message.error(errMsg(e));
          }
        }}
      >
        {/* R13 九字段：姓名/关联客户/性别/身份/部门/职务/手机/微信/联系特征 */}
        <Form.Item name="name" label="姓名" rules={[{ required: true }]}><Input /></Form.Item>
        <Form.Item name="customer_id" label="关联客户" rules={[{ required: true, message: "请选择关联客户" }]} initialValue={props.customerId ?? undefined}>
          <Select
            showSearch optionFilterProp="label" disabled={!!props.customerId}
            placeholder="搜索并选择客户"
            options={allCustomers.map((c) => ({ value: c.id, label: c.name }))}
          />
        </Form.Item>
        <Form.Item name="gender" label="性别">
          <Select allowClear style={{ width: 100 }} options={[{ value: "M", label: "男" }, { value: "F", label: "女" }]} />
        </Form.Item>
        <Form.Item name="role" label="身份">
          <Select allowClear showSearch optionFilterProp="label" options={options("contact_role")} />
        </Form.Item>
        <Form.Item name="dept" label="部门">
          <Select allowClear showSearch optionFilterProp="label" options={options("contact_dept")} />
        </Form.Item>
        <Form.Item name="title" label="职务"><Input /></Form.Item>
        <Form.Item name="phone" label="手机" rules={phoneRule()}><Input /></Form.Item>
        <Form.Item name="wechat" label="微信"><Input /></Form.Item>
        <Form.Item name="profile_tags" label="联系特征">
          <Select
            mode="multiple" allowClear showSearch optionFilterProp="label"
            placeholder="选填：画像 10 维标签"
            options={options("contact_profile")}
          />
        </Form.Item>
        <Button type="primary" htmlType="submit" block>保存</Button>
      </Form>
    </Modal>
  );
}

/** 转移客户（原 360 操作，R13 平铺后由客户页操作列触发）。 */
export function TransferModal(props: {
  open: boolean;
  customer: Customer | null;
  onClose: () => void;
  onDone: () => void;
}) {
  const [users, setUsers] = useState<User[]>([]);
  const [ownerId, setOwnerId] = useState<number | null>(null);
  const [withRelated, setWithRelated] = useState(true);

  useEffect(() => {
    if (props.open) {
      setOwnerId(null);
      // 用精简人员列表（/users 是用户管理接口，销售被授权转移时会被 403）
      client.get<User[]>("/users/options").then((r) => setUsers(r.data)).catch((e) => message.error(errMsg(e)));
    }
  }, [props.open]);

  return (
    <Modal
      title={props.customer ? `转移客户：${props.customer.name}` : "转移客户"}
      open={props.open && !!props.customer}
      onCancel={props.onClose}
      okText="确认转移"
      onOk={async () => {
        if (!ownerId) return message.warning("请选择新负责人");
        try {
          await client.post(`/customers/${props.customer!.id}/transfer`, {
            new_owner_id: ownerId,
            with_related: withRelated,
          });
          message.success("已转移");
          props.onDone();
        } catch (e) {
          message.error(errMsg(e));
        }
      }}
    >
      <Space direction="vertical" style={{ width: "100%" }}>
        <Select
          style={{ width: "100%" }}
          placeholder="新负责人"
          value={ownerId}
          onChange={setOwnerId}
          options={users.filter((u) => u.is_active).map((u) => ({ value: u.id, label: `${u.name}（${u.username}）` }))}
        />
        <Select
          style={{ width: "100%" }}
          value={withRelated}
          onChange={setWithRelated}
          options={[
            { value: true, label: "连带转移进行中机会/待付订单" },
            { value: false, label: "仅转移客户本身" },
          ]}
        />
      </Space>
    </Modal>
  );
}

/** 联系人管理（原 360 联系人 Tab，R13 平铺后由客户页操作列触发）。 */
export function ContactManageModal(props: {
  open: boolean;
  customerId: number | null;
  onClose: () => void;
  onChanged: () => void;
}) {
  const [contacts, setContacts] = useState<Contact[]>([]);
  const [editing, setEditing] = useState<Contact | null>(null);
  const [formOpen, setFormOpen] = useState(false);

  const fetchContacts = () => {
    if (props.customerId == null) return;
    client.get<Contact[]>(`/customers/${props.customerId}/contacts`)
      .then((r) => setContacts(r.data))
      .catch((e) => message.error(errMsg(e)));
  };

  useEffect(() => {
    if (props.open) fetchContacts();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [props.open, props.customerId]);

  const remove = (r: Contact) => {
    Modal.confirm({
      title: "删除联系人？",
      content: "有关联机会/订单时不可删除",
      okText: "删除",
      okButtonProps: { danger: true },
      onOk: async () => {
        try {
          await client.delete(`/customers/${props.customerId}/contacts/${r.id}`);
          message.success("已删除");
          fetchContacts();
          props.onChanged();
        } catch (e) {
          message.error(errMsg(e));
        }
      },
    });
  };

  return (
    <Modal
      title="联系人管理" open={props.open} onCancel={props.onClose} footer={null}
      width="min(900px, 100%)"
    >
      <Button
        size="small" type="primary" style={{ marginBottom: 8 }}
        onClick={() => { setEditing(null); setFormOpen(true); }}
      >
        新建联系人
      </Button>
      <Table
        rowKey="id" size="small" pagination={false} scroll={{ x: true }} dataSource={contacts}
        columns={[
          { title: "姓名", dataIndex: "name", render: (v: string, r: Contact) => (r.is_primary ? `⭐ ${v}` : v) },
          { title: "性别", dataIndex: "gender", width: 60, render: (v: string | null) => (v === "M" ? "男" : v === "F" ? "女" : "-") },
          { title: "身份", dataIndex: "role", render: (v: string | null) => <DictText type="contact_role" value={v} /> },
          { title: "部门", dataIndex: "dept", render: (v: string | null) => <DictText type="contact_dept" value={v} /> },
          { title: "职务", dataIndex: "title" },
          { title: "电话", dataIndex: "phone" },
          { title: "微信", dataIndex: "wechat" },
          {
            title: "操作", width: 130,
            render: (_: unknown, r: Contact) => (
              <Space>
                <Button size="small" onClick={() => { setEditing(r); setFormOpen(true); }}>编辑</Button>
                <Button size="small" danger onClick={() => remove(r)}>删除</Button>
              </Space>
            ),
          },
        ]}
      />
      <ContactDrawer
        open={formOpen}
        customerId={props.customerId ?? 0}
        editing={editing}
        onClose={() => setFormOpen(false)}
        onDone={() => { setFormOpen(false); fetchContacts(); props.onChanged(); }}
      />
    </Modal>
  );
}

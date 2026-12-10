/** 共享跟进表单抽屉（R13 跟进表）——完整方法论表单：
 * 跟单方式/沟通内容（18 项话题多选，Base 对齐）/补充说明/六维评级/应对策略/下次跟进；
 * 客户可选（独立跟进表需要），选完可点「查看客户详情」边看边录（Base 关联字段联动语义）。
 */

import { useEffect, useState } from "react";
import { Button, DatePicker, Drawer, Form, Input, message, Select, Space, Tag, Typography } from "antd";
import dayjs from "dayjs";
import { client, errMsg } from "../api/client";
import type { Activity, Contact, Customer } from "../api/types";
import { useDict } from "../stores/auth";
import { RATING_TEXT } from "./tagMaps";
import { LinkedDetailModal } from "../pages/CustomerDetail";

/** R13 表单回显（与后端 compute_scores 同口径）：进度=沟通内容勾选数；质量=六维计数规则 */
function deriveScores(checklist: string[] | null | undefined, ratings: (string | null | undefined)[]) {
  const list = checklist || [];
  const progress = list.length;
  let quality: string | null = null;
  const filled = ratings.filter((r) => r);
  if (filled.length === 0) quality = null;
  else if (filled.length < 6) quality = "C";
  else {
    const c = ratings.filter((r) => r === "C").length;
    const a = ratings.filter((r) => r === "A").length;
    const b = ratings.filter((r) => r === "B").length;
    quality = c >= 3 ? "C" : a >= 4 ? "A" : b >= 4 ? "B" : "C";
  }
  return { progress, quality };
}

const RATING_DIMS: { field: string; label: string }[] = [
  { field: "rating_urgency", label: "需求紧迫度" },
  { field: "rating_funding", label: "资金敏感度" },
  { field: "rating_decision", label: "决策精准度" },
  { field: "rating_company", label: "公司认可度" },
  { field: "rating_product", label: "产品认可度" },
  { field: "rating_personal", label: "个人认可度" },
];

export function ActivityFormDrawer(props: {
  open: boolean;
  customerId?: number | null; // 传入则固定客户；否则显示客户选择器（跟进表独立录入）
  activity?: import("../api/types").Activity | null; // R13：传入则为编辑模式（本人名下跟进可改）
  onClose: () => void;
  onDone: () => void;
}) {
  const [form] = Form.useForm();
  const { options, load } = useDict();
  const [customers, setCustomers] = useState<Customer[]>([]);
  const [contacts, setContacts] = useState<Contact[]>([]);
  const [chosenCustomerId, setChosenCustomerId] = useState<number | null>(props.customerId ?? null);
  // R16：该客户历史已沟通话题（累计）——新建跟进时锁定为只读，本次只能追加
  const [lockedTopics, setLockedTopics] = useState<string[]>([]);
  // R16：上一次跟进（最近一条）——新建时带入六维评级与跟单质量
  const [lastActivity, setLastActivity] = useState<Activity | null>(null);
  // 关联字段联动（Base 双击语义）：录入时可打开客户概览（R13：360 退役改弹窗）
  const [peekCustomer, setPeekCustomer] = useState<{ type: "customer"; data: Customer } | null>(null);

  const openPeekCustomer = async (id: number | null) => {
    if (!id) return;
    try {
      const { data } = await client.get<{ customer: Customer }>(`/customers/${id}/360`);
      setPeekCustomer({ type: "customer", data: data.customer });
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  const editing = props.activity ?? null;
  const fixedCustomer = props.customerId != null;
  const lockedCustomer = fixedCustomer || !!editing; // R13：编辑模式客户不可换

  useEffect(() => {
    if (props.open) {
      void load();
      form.resetFields();
      setContacts([]);
      setLockedTopics([]);
      setLastActivity(null);
      if (editing) {
        // R13 编辑模式：回填既有记录（客户固定为原客户，用记录自带客户名显示）
        const a = editing;
        setCustomers(a.customer_id ? [{ id: a.customer_id, name: a.customer_name || `客户#${a.customer_id}` } as Customer] : []);
        setChosenCustomerId((a.customer_id as number) ?? null);
        form.setFieldsValue({
          method: a.method,
          quality: a.quality ?? undefined,
          checklist: a.checklist ?? undefined,
          content: a.content,
          rating_urgency: a.rating_urgency ?? undefined,
          rating_funding: a.rating_funding ?? undefined,
          rating_decision: a.rating_decision ?? undefined,
          rating_company: a.rating_company ?? undefined,
          rating_product: a.rating_product ?? undefined,
          rating_personal: a.rating_personal ?? undefined,
          strategy: a.strategy ?? undefined,
          next_step: a.next_step ?? undefined,
          contact_ids: a.contact_ids ?? undefined,
        });
        form.setFieldValue("occurred_at", a.occurred_at ? dayjs(String(a.occurred_at)) : dayjs());
      } else {
        setChosenCustomerId(props.customerId ?? null);
        // R16：跟单日期默认今天（原注释宣称但未落地，导致每次都必须手选才能保存）
        form.setFieldValue("occurred_at", dayjs());
        // R12 观察1：锁定客户也拉列表，Select 显示客户名而非内部 ID
        client.get<{ items: Customer[] }>("/customers", { params: { page_size: 100 } })
          .then((r) => setCustomers(r.data.items))
          .catch(() => undefined);
      }
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [props.open, props.customerId, props.activity?.id]);

  useEffect(() => {
    if (!props.open) return; // 关闭态不拉数据
    let cancelled = false; // 快速切换客户时丢弃过期响应，避免串档
    if (chosenCustomerId) {
      client.get<Contact[]>(`/customers/${chosenCustomerId}/contacts`)
        .then((r) => setContacts(r.data))
        .catch(() => setContacts([]));
      // R13：预填该客户历史沟通内容（话题并集）——跟单进度为累计口径，避免每次只勾本次导致进度回退
      // R16：历史话题锁定只读（灰色不可取消），六维评级/跟单质量带入上一次跟进的数据
      if (!editing) {
        setLockedTopics([]);
        setLastActivity(null);
        // 切换客户时先清掉上一个客户带入的评级，避免串档
        RATING_DIMS.forEach((d) => form.setFieldValue(d.field, undefined));
        form.setFieldValue("quality", undefined);
        client.get<{ items: Activity[] }>("/activities", {
          params: { customer_id: chosenCustomerId, page_size: 100 },
        })
          .then((r) => {
            if (cancelled) return;
            const items = r.data.items || [];
            const union = Array.from(new Set(items.flatMap((a) => a.checklist || [])));
            union.sort((a, b) => a.localeCompare(b, undefined, { numeric: true }));
            setLockedTopics(union);
            form.setFieldValue("checklist", union);
            const last = items[0] ?? null; // 列表按 occurred_at 倒序，首条=上一次跟进
            setLastActivity(last);
            if (last) {
              RATING_DIMS.forEach((d) =>
                form.setFieldValue(d.field, (last as unknown as Record<string, unknown>)[d.field] ?? undefined),
              );
              form.setFieldValue("quality", last.quality ?? undefined);
            }
          })
          .catch(() => undefined);
      }
    } else {
      setContacts([]);
      setLockedTopics([]);
      setLastActivity(null);
    }
    return () => {
      cancelled = true;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [props.open, chosenCustomerId, editing]);

  const chosenCustomer = customers.find((c) => c.id === chosenCustomerId);

  return (
    <Drawer title={editing ? "编辑跟进" : "记跟进"} open={props.open} onClose={props.onClose} width="min(560px, 100%)">
      <Form
        form={form} layout="vertical"
        initialValues={{ method: "phone" }}
        onFinish={async (values) => {
          try {
            // R16：历史话题（只读）合并回提交值，保证累计口径不回退
            const checklist = Array.from(new Set([...lockedTopics, ...(values.checklist || [])]));
            const payload = { ...values, checklist, customer_id: chosenCustomerId };
            if (!payload.customer_id) return message.warning("请先选择关联客户");
            // R13：沟通内容=话题多选，至少勾选一项
            if (checklist.length === 0) {
              return message.warning("请至少勾选一个沟通话题");
            }
            if (values.occurred_at) {
              payload.occurred_at = values.occurred_at.hour(12).minute(0).second(0).format("YYYY-MM-DD HH:mm:ss");
            }
            if (editing) {
              // R13 编辑：客户不可换，仅提交内容字段
              const { customer_id: _c, ...body } = payload;
              await client.patch(`/activities/${editing.id}`, body);
              message.success("已保存");
            } else {
              await client.post("/activities", payload);
              message.success("已记录");
            }
            form.resetFields();
            props.onDone();
          } catch (e) {
            message.error(errMsg(e));
          }
        }}
      >
        {/* R13：跟单日期（默认今天） */}
        <Form.Item name="occurred_at" label="跟单日期" rules={[{ required: true, message: "请选择跟单日期" }]}>
          <DatePicker style={{ width: "100%" }} placeholder="选择跟单日期" />
        </Form.Item>
        <Form.Item name="method" label="跟单方式" rules={[{ required: true }]}>
          <Select showSearch optionFilterProp="label" options={options("touch_method")} />
        </Form.Item>
        <Form.Item
          name="contact_ids" label="沟通对象（可多选）"
          extra={contacts.length > 0 ? "本次沟通到的联系人，可多选（选填）" : "选择客户后可选沟通对象"}
        >
          <Select
            mode="multiple" allowClear showSearch optionFilterProp="label"
            placeholder="选择本次沟通到的联系人（选填）"
            options={contacts.map((c) => ({ value: c.id, label: c.name }))}
          />
        </Form.Item>
        <Form.Item label="关联客户" required extra={fixedCustomer ? undefined : "选择后可点右侧「查看客户详情」边看历史跟进边录入"}>
          <Space.Compact style={{ width: "100%" }}>
            <Select
              style={{ flex: 1 }} showSearch optionFilterProp="label"
              placeholder="搜索并选择客户" disabled={lockedCustomer}
              value={chosenCustomerId}
              options={(lockedCustomer && !chosenCustomer ? [] : customers).map((c) => ({ value: c.id, label: c.name }))}
              onChange={(v) => { setChosenCustomerId(v); form.setFieldValue("contact_ids", undefined); }}
            />
            <Button disabled={!chosenCustomerId} onClick={() => void openPeekCustomer(chosenCustomerId)}>
              查看客户详情
            </Button>
          </Space.Compact>
        </Form.Item>
        <Form.Item
          name="checklist" label="沟通内容（多选话题）"
          extra={
            lockedTopics.length
              ? `灰色话题为历史已沟通（累计 ${lockedTopics.length} 项，只读不可取消）；本次新推进的环节继续勾选追加`
              : "选择客户后自动带入历史勾选话题（累计口径）；本次新推进的环节继续追加勾选"
          }
        >
          <Select
            mode="multiple" showSearch optionFilterProp="label"
            placeholder="选择本次沟通到的话题"
            options={options("comm_checklist").map((o) => ({ ...o, disabled: lockedTopics.includes(o.value) }))}
            tagRender={(tag) => {
              // R16：历史话题渲染为灰色只读标签（无删除按钮），只能追加不能取消
              if (lockedTopics.includes(tag.value as string)) {
                return (
                  <Tag
                    style={{
                      marginInlineEnd: 4, background: "#f5f5f5",
                      color: "rgba(0, 0, 0, 0.45)", borderColor: "#e8e8e8",
                    }}
                  >
                    {tag.label}
                  </Tag>
                );
              }
              return (
                <Tag closable onClose={tag.onClose} style={{ marginInlineEnd: 4 }}>
                  {tag.label}
                </Tag>
              );
            }}
          />
        </Form.Item>
        <Form.Item
          label="六维评级（评完自动计算跟单质量）"
          extra={lastActivity ? `已带入上一次跟进（${String(lastActivity.occurred_at).slice(0, 10)}）的六维评级与跟单质量，有变化可直接修改` : undefined}
          style={{ marginBottom: 0 }}
        >
          <Space size={[8, 0]} wrap>
            {RATING_DIMS.map((d) => (
              <Form.Item key={d.field} name={d.field} label={d.label} style={{ marginBottom: 8 }}>
                <Select
                  allowClear style={{ width: 158 }} placeholder="未评"
                  options={(["A", "B", "C"] as const).map((g) => ({ value: g, label: `${g}级 · ${RATING_TEXT[d.field][g]}` }))}
                />
              </Form.Item>
            ))}
          </Space>
        </Form.Item>
        {/* R13：进度按勾选实时回显；质量手动填写 */}
        <DerivedScores form={form} />
        <Form.Item name="quality" label="跟单质量" initialValue={null}>
          <Select
            allowClear placeholder="手动评级（选填）"
            style={{ width: 180 }}
            options={[
              { value: "A", label: "A级" },
              { value: "B", label: "B级" },
              { value: "C", label: "C级" },
            ]}
          />
        </Form.Item>
        <Form.Item name="strategy" label="应对策略">
          <Input.TextArea rows={2} placeholder="如：对方关注价格，下次带方案报价" />
        </Form.Item>
        <Form.Item name="next_step" label="下一步工作">
          <Input.TextArea rows={2} placeholder="如：周三前发案例集，周五电话复盘" />
        </Form.Item>
        <Button type="primary" htmlType="submit" block>保存</Button>
      </Form>

      {/* 关联联动：客户概览（R13：360 退役） */}
      <LinkedDetailModal detail={peekCustomer} onClose={() => setPeekCustomer(null)} />
    </Drawer>
  );
}


/** R13：跟单进度/质量实时回显（勾选话题与六维后自动计算，只读展示）。 */
function DerivedScores(props: { form: ReturnType<typeof Form.useForm>[0] }) {
  const checklist = Form.useWatch("checklist", props.form);
  const dims = ["rating_urgency", "rating_funding", "rating_decision", "rating_company", "rating_product", "rating_personal"];
  const ratings = dims.map((f) => Form.useWatch(f, props.form));
  const { progress } = deriveScores(checklist, ratings);
  return (
    <div style={{ display: "flex", gap: 24, padding: "8px 12px", background: "#f7f8fa", borderRadius: 8, marginBottom: 16 }}>
      <span>
        <Typography.Text type="secondary">跟单进度 </Typography.Text>
        <Typography.Text strong>{progress}/20</Typography.Text>
        <Typography.Text type="secondary" style={{ marginLeft: 6, fontSize: 12 }}>（按沟通内容勾选数自动计算；跟单质量手动填写）</Typography.Text>
      </span>

    </div>
  );
}

/** R12 转化向导（从 Leads.tsx 抽出）：客户步=新建客户同口径全字段必填（预填线索信息），联系人步=新增联系人同口径。 */
import { useEffect, useState } from "react";
import { Button, Drawer, Form, Input, InputNumber, message, Select, Slider, Space, Steps, Tag } from "antd";
import { client, errMsg } from "../api/client";
import type { Lead } from "../api/types";
import { useDict } from "../stores/auth";
import { nonNegativeRule, phoneRule } from "../utils/validators";

export function ConvertLeadDrawer(props: { lead: Lead | null; onClose: () => void; onDone: () => void }) {
  const [form] = Form.useForm();
  const [step, setStep] = useState(0);
  const [matches, setMatches] = useState<{ customer_id: number; name: string; reason: string }[]>([]);
  const [mergeId, setMergeId] = useState<number | null>(null);
  const [productOptions, setProductOptions] = useState<{ value: number; label: string }[]>([]);
  const { options: dictOptions, load } = useDict();
  useEffect(() => { if (props.lead) void load(); }, [props.lead, load]);
  useEffect(() => {
    if (!props.lead) return;
    client
      .get("/products", { params: { page_size: 100, status: "on_sale" } })
      .then((r) => setProductOptions(r.data.items.map((x: { id: number; code: string; name: string }) => ({ value: x.id, label: `${x.code} ${x.name}` }))))
      .catch(() => undefined);
  }, [props.lead]);
  const industryOptions = dictOptions("industry");
  const sourceOptions = dictOptions("customer_source");
  const profileOptions = dictOptions("customer_profile");
  const deptOptions = dictOptions("contact_dept");
  const roleOptions = dictOptions("contact_role");
  const contactProfileOptions = dictOptions("contact_profile");
  const createOpp = Form.useWatch("create_opportunity", form);

  useEffect(() => {
    if (props.lead) {
      setStep(0);
      setMergeId(null);
      form.setFieldsValue({
        customer: {
          name: props.lead.name,
          source: props.lead.source,
          phone: props.lead.phone,
          wechat: props.lead.wechat,
          main_business: props.lead.main_business,
          website: props.lead.website,
          address: props.lead.address,
        },
        contact: { name: "", phone: props.lead.phone },
        create_opportunity: false,
      });
      client
        .get(`/leads/${props.lead.id}/convert-preview`)
        .then((r) => setMatches(r.data.matches || []))
        .catch(() => setMatches([]));
    }
  }, [props.lead, form]);

  const submit = async () => {
    if (!props.lead) return;
    const values = await form.validateFields().catch(() => null);
    if (!values) {
      message.error("请先补全必填项（返回上一步检查）");
      return;
    }
    try {
      const payload: Record<string, unknown> = {
        customer: values.customer,
        contact: values.contact?.name ? values.contact : null,
        create_opportunity: !!values.create_opportunity,
        merge_into_customer_id: mergeId,
      };
      if (values.create_opportunity) {
        // R15：与「新建机会」弹窗字段对齐（customer_id 取新建客户，name 后端自动生成）
        payload.amount = values.amount;
        payload.product_ids = values.product_ids;
        payload.priority = values.priority;
        payload.win_rate = values.win_rate;
        payload.expected_date = values.expected_date;
        payload.actual_amount = values.actual_amount;
        payload.actual_date = values.actual_date;
      }
      await client.post(`/leads/${props.lead.id}/convert`, payload);
      message.success("转化成功");
      props.onDone();
    } catch (e) {
      message.error(errMsg(e));
    }
  };

  return (
    <Drawer title={`转化线索：${props.lead?.name || ""}`} open={!!props.lead} onClose={props.onClose} width="min(560px, 100%)">
      <Steps
        size="small" current={step}
        items={[{ title: "客户信息" }, { title: "联系人" }, { title: "创建机会?" }]}
        style={{ marginBottom: 16 }}
      />
      {matches.length > 0 && mergeId === null && step === 0 && (
        <div style={{ marginBottom: 12, padding: 12, background: "#fffbe6", borderRadius: 6 }}>
          发现 {matches.length} 个疑似重复客户：
          {matches.map((m) => (
            <div key={m.customer_id}>
              <a onClick={() => setMergeId(m.customer_id)}>{m.name}</a>
              （按{m.reason === "phone" ? "电话" : "微信"}匹配）→ <a onClick={() => setMergeId(m.customer_id)}>合并</a>
            </div>
          ))}
          <div style={{ marginTop: 8 }}>
            <Tag color={mergeId ? "green" : "blue"}>{mergeId ? `将合并到客户 #${mergeId}` : "默认新建客户"}</Tag>
            {mergeId && <a onClick={() => setMergeId(null)}>改为新建</a>}
          </div>
        </div>
      )}
      <Form form={form} layout="vertical">
        <div style={{ display: step === 0 ? "block" : "none" }}>
          <Form.Item name={["customer", "name"]} label="客户名称" rules={[{ required: true, message: "请填写客户名称" }]}>
            <Input disabled={!!mergeId} maxLength={200} />
          </Form.Item>
          <Space size="large" wrap>
            <Form.Item name={["customer", "industry"]} label="所属行业" rules={[{ required: true, message: "必填" }]}>
              <Select disabled={!!mergeId} allowClear showSearch optionFilterProp="label" style={{ width: 180 }} options={industryOptions} />
            </Form.Item>
            <Form.Item name={["customer", "source"]} label="客户来源" rules={[{ required: true, message: "必填" }]}>
              <Select disabled={!!mergeId} allowClear showSearch optionFilterProp="label" style={{ width: 180 }} options={sourceOptions} />
            </Form.Item>
          </Space>
          <Form.Item name={["customer", "main_business"]} label="主营业务" rules={[{ required: true, message: "必填" }]}>
            <Input disabled={!!mergeId} placeholder="如：AI 营销服务" />
          </Form.Item>
          <Form.Item name={["customer", "target_group"]} label="面向群体" rules={[{ required: true, message: "必填" }]}>
            <Input disabled={!!mergeId} placeholder="如：中小企业主" />
          </Form.Item>
          <Form.Item name={["customer", "address"]} label="经营地址" rules={[{ required: true, message: "必填" }]}>
            <Input disabled={!!mergeId} placeholder="省市区 + 详细地址" />
          </Form.Item>
          <Form.Item
            name={["customer", "website"]} label="官方网址（选填）"
            rules={[{ type: "url", message: "请输入合法网址或留空" }]}
          >
            <Input disabled={!!mergeId} placeholder="https://example.com（留空则显示暂无）" />
          </Form.Item>
          <Form.Item
            name={["customer", "profile_tags"]} label="客户方特征（画像 7 维 20 项）"
            rules={[{ required: true, message: "必填：至少选择一项画像标签" }]}
            extra="选项前缀即维度：1 行业地位 / 2 发展态势 / 3 竞争优势 / 4 资产模式 / 5 信用口碑 / 6 决策风格 / 7 采购模式"
          >
            <Select disabled={!!mergeId} mode="multiple" allowClear showSearch optionFilterProp="label" options={profileOptions} />
          </Form.Item>
          <Form.Item name={["customer", "phone"]} label="电话（选填）" rules={phoneRule()}><Input /></Form.Item>
        </div>
        <div style={{ display: step === 1 ? "block" : "none" }}>
          <Form.Item
            name={["contact", "name"]} label="联系人姓名"
            dependencies={[["contact", "phone"], ["contact", "role"], ["contact", "wechat"]]}
            rules={[
              ({ getFieldValue }) => ({
                validator: (_, v) => {
                  const hasOther = getFieldValue(["contact", "phone"]) || getFieldValue(["contact", "role"]) || getFieldValue(["contact", "wechat"]);
                  if (!v && hasOther) return Promise.reject(new Error("已填写电话/身份/微信时，联系人姓名必填"));
                  return Promise.resolve();
                },
              }),
            ]}
          >
            <Input />
          </Form.Item>
          <Form.Item name={["contact", "role"]} label="身份">
            <Select allowClear showSearch optionFilterProp="label" options={roleOptions} />
          </Form.Item>
          <Form.Item name={["contact", "dept"]} label="部门">
            <Select allowClear showSearch optionFilterProp="label" options={deptOptions} />
          </Form.Item>
          <Form.Item name={["contact", "title"]} label="职务"><Input placeholder="如：董事长/总经理（选填）" /></Form.Item>
          <Form.Item name={["contact", "gender"]} label="性别">
            <Select allowClear style={{ width: 100 }} options={[{ value: "M", label: "男" }, { value: "F", label: "女" }]} />
          </Form.Item>
          <Form.Item name={["contact", "phone"]} label="手机" rules={phoneRule()}><Input /></Form.Item>
          <Form.Item name={["contact", "wechat"]} label="微信"><Input /></Form.Item>
          <Form.Item
            name={["contact", "profile_tags"]} label="联系人特征（画像 10 维 21 项）"
            extra="选项前缀即维度编号（1~10），如 1.1 务实落地型"
          >
            <Select mode="multiple" allowClear showSearch optionFilterProp="label" options={contactProfileOptions} />
          </Form.Item>
        </div>
        <div style={{ display: step === 2 ? "block" : "none" }}>
          <Form.Item name="create_opportunity" label="同时创建机会" initialValue={false}>
            <Select options={[{ value: true, label: "是" }, { value: false, label: "否" }]} />
          </Form.Item>
          {createOpp === true && (
            <>
              <Form.Item
                name="amount" label="商机金额/元"
                rules={[...nonNegativeRule("商机金额"), { required: true, message: "必填" }]}
              >
                <InputNumber min={0} style={{ width: "100%" }} />
              </Form.Item>
              <Form.Item
                name="product_ids" label="商机类型（关联产品，可多选）"
                rules={[{ required: true, message: "请选择商机类型" }]}
              >
                <Select mode="multiple" allowClear showSearch optionFilterProp="label" options={productOptions} />
              </Form.Item>
              <Form.Item
                name="priority" label="优先程度"
                rules={[{ required: true, message: "请选择优先程度" }]}
              >
                <Select
                  options={[
                    { value: "high", label: "高" },
                    { value: "medium", label: "中" },
                    { value: "low", label: "低" },
                  ]}
                />
              </Form.Item>
              <Form.Item
                name="win_rate" label="赢率预测（%）"
                rules={[{ required: true, message: "请拖动选择赢率" }]} initialValue={20}
              >
                <Slider min={0} max={100} step={1} marks={{ 0: "0%", 25: "25%", 50: "50%", 75: "75%", 100: "100%" }} />
              </Form.Item>
              <Form.Item
                name="expected_date" label="预计成交日期"
                rules={[{ required: true, message: "请选择预计成交日期" }]}
              >
                <Input type="date" />
              </Form.Item>
              <Form.Item name="actual_amount" label="实际成交金额/元（选填，补录已成交）">
                <InputNumber min={0} style={{ width: "100%" }} />
              </Form.Item>
              <Form.Item name="actual_date" label="实际成交日期（选填）">
                <Input type="date" />
              </Form.Item>
            </>
          )}
        </div>
      </Form>
      <Space style={{ marginTop: 16 }}>
        {step > 0 && <Button onClick={() => setStep(step - 1)}>上一步</Button>}
        {step < 2 && <Button type="primary" onClick={() => setStep(step + 1)}>下一步</Button>}
        {step === 2 && <Button type="primary" onClick={submit}>提交转化</Button>}
      </Space>
    </Drawer>
  );
}

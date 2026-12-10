/** 线索池：列表 + 新建 + 详情 + 转化三步向导（04 §2.2）。 */

import { useCallback, useEffect, useState } from "react";
import {
  Button, Drawer, Form, Input, message, Modal, Pagination, Select, Space, Table, Tag, Typography,
} from "antd";
import { client, errMsg, type Page } from "../api/client";
import type { DictOption, Lead } from "../api/types";
import { useDict } from "../stores/auth";
import { useIsMobile } from "../hooks/useIsMobile";
import { MobileCards } from "../components/MobileCards";
import { useColumnSettings } from "../components/ColumnSettings";
import { FilterBar, type FilterCond, type FilterField } from "../components/FilterBar";
import { usePerms } from "../hooks/usePerms";
import { phoneRule } from "../utils/validators";
import { ConvertLeadDrawer } from "../components/ConvertLeadDrawer";

/** 黑盒 LEAD-03：转化是生成客户/联系人的不可逆动作，先二次确认再进向导。 */
function confirmConvert(lead: Lead, onConfirm: (lead: Lead) => void) {
  Modal.confirm({
    title: `转化线索：${lead.name}`,
    content: "转化将生成客户/联系人（不可逆），确认进入转化向导？",
    okText: "继续转化",
    cancelText: "取消",
    onOk: () => onConfirm(lead),
  });
}

export default function Leads() {
  const [data, setData] = useState<Page<Lead>>({ items: [], total: 0, page: 1, page_size: 20 });
  const [loading, setLoading] = useState(false);
  const [filters] = useState<{ keyword?: string }>({});
  const [createOpen, setCreateOpen] = useState(false);
  const [importOpen, setImportOpen] = useState(false);
  const [convertLead, setConvertLead] = useState<Lead | null>(null);
  const [editTarget, setEditTarget] = useState<Lead | null>(null);
  const { options, load } = useDict();
  const isMobile = useIsMobile();
  // R13 权限驱动的按钮显隐
  const authUser = JSON.parse(localStorage.getItem("crm_user") || "{}");
  const { hasPerm } = usePerms(authUser.permissions, authUser.role);
  // R13 飞书式筛选
  const [filterConds, setFilterConds] = useState<FilterCond[]>([]);
  const FILTER_FIELDS: FilterField[] = [
    { key: "name", label: "线索名称" },
    { key: "phone", label: "电话" },
    { key: "wechat", label: "微信" },
    { key: "source", label: "来源", type: "select", options: options("lead_source").map((o) => ({ value: o.value, label: o.label })) },
    { key: "status", label: "状态", type: "select", options: [{ value: "new", label: "新建" }, { value: "working", label: "跟进中" }, { value: "converted", label: "已转化" }, { value: "invalid", label: "已无效" }] },
    { key: "main_business", label: "主营" },
    { key: "created_at", label: "创建日期", type: "date" },
    { key: "updated_at", label: "最近动态", type: "date" },
    { key: "remark", label: "备注" },
  ];

  const fetchList = useCallback(
    async (page = 1) => {
      setLoading(true);
      try {
        const { data } = await client.get<Page<Lead>>("/leads", {
          params: { filters: filterConds.length ? JSON.stringify(filterConds) : undefined, page, page_size: 20, ...filters },
        });
        setData(data);
      } catch (e) {
        message.error(errMsg(e));
      } finally {
        setLoading(false);
      }
    },
    // 依赖必须带 filterConds：漏了它 fetchList 会一直是首帧闭包，筛选条件永远传不进请求
    [filters, filterConds],
  );

  useEffect(() => {
    void load();
    void fetchList(1);
  }, [fetchList, load, filterConds]);

  const invalidate = (lead: Lead) => {
    let reason = "";
    Modal.confirm({
      title: "标记无效线索",
      content: <Input placeholder="无效原因（必填）" onChange={(e) => (reason = e.target.value)} />,
      onOk: async () => {
        if (!reason) return message.warning("请填写原因");
        await client.post(`/leads/${lead.id}/invalidate`, { reason });
        message.success("已标无效");
        void fetchList(data.page);
      },
    });
  };



  const baseColumns = [
    // 黑盒 LEAD-03 / R4 BUG-2：名称点击进详情（Button 形态保证可点）
    { title: "名称", dataIndex: "name", fixed: "left" as const, ellipsis: true },
    { title: "来源", dataIndex: "source", render: (v: string) => options("lead_source").find((o) => o.value === v)?.label || v || "-" },
    { title: "电话", dataIndex: "phone" },
    { title: "主营业务", dataIndex: "main_business", ellipsis: true },
    { title: "地址", dataIndex: "address", ellipsis: true },
    { title: "更新时间", dataIndex: "updated_at", render: (v: string) => v?.slice(0, 16).replace("T", " ") },
    { title: "备注", dataIndex: "remark", ellipsis: true, render: (v: string | null) => v || "-" },
    {
      title: "操作",
      render: (_: unknown, r: Lead) => (
        <Space>
          {(r.status === "new" || r.status === "working") && (
            <>
              {hasPerm("leads.update") && (
                <Button size="small" onClick={() => setEditTarget(r)}>编辑</Button>
              )}
              {hasPerm("leads.convert") && (
                <Button size="small" type="primary" onClick={() => confirmConvert(r, setConvertLead)}>转化</Button>
              )}
              {hasPerm("leads.invalidate") && (
                <Button size="small" danger onClick={() => invalidate(r)}>标无效</Button>
              )}
            </>
          )}
          {r.status === "converted" && <Tag color="success">已转化</Tag>}
          {r.status === "invalid" && <Tag color="red">已无效</Tag>}
          {r.remark?.startsWith("【系统回收】") && <Tag color="orange">已回收</Tag>}
        </Space>
      ),
    },
  ];

  // R13 列设置（冻结/隐藏，右键表头）
  const { columns, onHeaderContextMenu, panel } = useColumnSettings("leads", baseColumns);

  return (
    <div className="page">
      <div className="page-header">
        <Typography.Title level={4}>线索池</Typography.Title>
        <Space>
          {hasPerm("leads.create") && <Button onClick={() => setImportOpen(true)}>导入</Button>}
          {hasPerm("leads.create") && <Button type="primary" onClick={() => setCreateOpen(true)}>新建线索</Button>}
          <FilterBar fields={FILTER_FIELDS} value={filterConds} onChange={setFilterConds} />
          {panel}
        </Space>
      </div>
      {isMobile ? (
        <>
          <MobileCards
            items={data.items}
            renderItem={(r) => (
              <>
                <div className="mobile-card-title">
                  {r.name}
                  {r.status === "converted" && <Tag color="success" style={{ marginInlineStart: 6 }}>已转化</Tag>}
                  {r.status === "invalid" && <Tag color="red" style={{ marginInlineStart: 6 }}>已无效</Tag>}
                </div>
                {r.phone && <div className="mobile-card-line">电话：{r.phone}</div>}
                {r.main_business && <div className="mobile-card-line">主营：{r.main_business}</div>}
                <div className="mobile-card-line">
                  来源：{options("lead_source").find((o) => o.value === r.source)?.label || r.source || "-"}
                </div>
                <div className="mobile-card-actions">
                  {r.status !== "converted" && r.status !== "invalid" && (
                    <>
                      {hasPerm("leads.update") && <Button size="small" onClick={() => setEditTarget(r)}>编辑</Button>}
                      {hasPerm("leads.convert") && <Button size="small" type="primary" onClick={() => confirmConvert(r, setConvertLead)}>转化</Button>}
                      {hasPerm("leads.invalidate") && <Button size="small" danger onClick={() => invalidate(r)}>标无效</Button>}
                    </>
                  )}
                </div>
              </>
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
            scroll={{ x: 1700 }}
            pagination={{
              current: data.page, pageSize: data.page_size, total: data.total,
              onChange: (p) => void fetchList(p), showSizeChanger: false,
            }}
          />
        </div>
      )}
      <CreateDrawer
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        onCreated={() => { setCreateOpen(false); void fetchList(1); }}
        sourceOptions={options("lead_source")}
      />
      <LeadEditDrawer
        lead={editTarget}
        onClose={() => setEditTarget(null)}
        onDone={() => { setEditTarget(null); void fetchList(data.page); }}
      />
      <ConvertLeadDrawer
        lead={convertLead}
        onClose={() => setConvertLead(null)}
        onDone={() => { setConvertLead(null); void fetchList(data.page); }}
      />
      <ImportDrawer
        open={importOpen}
        onClose={() => setImportOpen(false)}
        onDone={() => { setImportOpen(false); void fetchList(1); }}
      />
    </div>
  );
}


function ImportDrawer(props: { open: boolean; onClose: () => void; onDone: () => void }) {
  const [file, setFile] = useState<File | null>(null);
  const [preview, setPreview] = useState<{ total: number; ok: unknown[]; err: { row: number; message: string }[] } | null>(null);
  const [loading, setLoading] = useState(false);

  const upload = async (confirm: boolean) => {
    if (!file) return message.warning("请先选择文件");
    setLoading(true);
    try {
      const fd = new FormData();
      fd.append("file", file);
      const { data } = await client.post(`/leads/import?confirm=${confirm}`, fd);
      if (!confirm) {
        setPreview(data);
      } else {
        message.success(`导入 ${data.imported} 条，失败 ${data.failed} 条`);
        // 黑盒 BUG-02：失败必须给出逐行原因
        if (data.errors?.length) {
          setPreview({ total: data.imported + data.failed, ok: [], err: data.errors });
        } else {
          setPreview(null);
          setFile(null);
          props.onDone();
        }
      }
    } catch (e) {
      message.error(errMsg(e));
    } finally {
      setLoading(false);
    }
  };

  return (
    <Drawer title="导入线索" open={props.open} onClose={props.onClose} width="min(480px, 100%)">
      <Space direction="vertical" style={{ width: "100%" }}>
        <Typography.Text type="secondary">
          CSV 列：线索名称*, 来源, 电话, 微信, 公司/个人, 备注（表头照抄，第一列必填）
        </Typography.Text>
        <input
          type="file" accept=".csv,.xlsx"
          onChange={(e) => { setFile(e.target.files?.[0] || null); setPreview(null); }}
        />
        <Space>
          <Button onClick={() => upload(false)} loading={loading} disabled={!file}>预览对错行</Button>
          <Button
            type="primary" onClick={() => upload(true)} loading={loading}
            disabled={!preview || preview.ok.length === 0}
          >
            确认入库
          </Button>
        </Space>
        {preview && (
          <div>
            <div>共 {preview.total} 行：有效 {preview.ok.length}，错误 {preview.err.length}</div>
            {preview.err.map((e) => (
              <div key={e.row} style={{ color: "#cf1322" }}>第 {e.row} 行：{e.message}</div>
            ))}
          </div>
        )}
      </Space>
    </Drawer>
  );
}

function CreateDrawer(props: {
  open: boolean; onClose: () => void; onCreated: () => void; sourceOptions: DictOption[];
}) {
  const [form] = Form.useForm();
  return (
    <Drawer title="新建线索" open={props.open} onClose={props.onClose} width="min(420px, 100%)" destroyOnClose>
      <Form
        form={form} layout="vertical"
        onFinish={async (values) => {
          try {
            await client.post("/leads", values);
            message.success("已创建");
            form.resetFields();
            props.onCreated();
          } catch (e) {
            message.error(errMsg(e));
          }
        }}
      >
        <Form.Item name="name" label="线索名称" rules={[{ required: true }]}>
          <Input maxLength={200} showCount />
        </Form.Item>
        <Form.Item name="source" label="来源">
          <Select allowClear options={props.sourceOptions} />
        </Form.Item>
        <Form.Item name="phone" label="电话" rules={phoneRule()}><Input /></Form.Item>
        <Form.Item name="main_business" label="主营业务"><Input placeholder="如：AI 营销服务（转化时带入客户）" /></Form.Item>
        <Form.Item name="website" label="官方网址" rules={[{ type: "url", message: "请输入合法网址或留空" }]}><Input placeholder="https://example.com" /></Form.Item>
        <Form.Item name="address" label="经营地址"><Input placeholder="省市区 + 详细地址" /></Form.Item>
        <Form.Item name="customer_type" label="客户类型">
          <Select allowClear options={[{ value: "company", label: "公司" }, { value: "personal", label: "个人" }]} />
        </Form.Item>
        <Form.Item name="remark" label="备注"><Input.TextArea rows={3} /></Form.Item>
        <Button type="primary" htmlType="submit" block>保存</Button>
      </Form>
    </Drawer>
  );
}


function LeadEditDrawer(props: { lead: Lead | null; onClose: () => void; onDone: () => void }) {
  const [form] = Form.useForm();
  const { options, load } = useDict();
  const lead = props.lead;

  useEffect(() => {
    if (lead) {
      void load();
      form.setFieldsValue({
        name: lead.name, phone: lead.phone, wechat: lead.wechat,
        source: lead.source, main_business: lead.main_business,
        website: lead.website, address: lead.address, remark: lead.remark,
      });
    }
  }, [lead, form, load]);

  return (
    <Drawer title="编辑线索" open={!!lead} onClose={props.onClose} width="min(480px, 100%)">
      <Form form={form} layout="vertical" onFinish={async (values) => {
        try {
          await client.patch("/leads/" + lead!.id, values);
          message.success("已保存");
          form.resetFields();
          props.onDone();
        } catch (e) {
          message.error(errMsg(e));
        }
      }}>
        <Form.Item name="name" label="线索名称" rules={[{ required: true }]}><Input /></Form.Item>
        <Form.Item name="phone" label="电话"><Input /></Form.Item>
        <Form.Item name="wechat" label="微信"><Input /></Form.Item>
        <Form.Item name="source" label="来源">
          <Select allowClear showSearch optionFilterProp="label" options={options("lead_source")} />
        </Form.Item>
        <Form.Item name="main_business" label="主营业务"><Input /></Form.Item>
        <Form.Item name="website" label="网站"><Input /></Form.Item>
        <Form.Item name="address" label="地址"><Input /></Form.Item>
        <Form.Item name="remark" label="备注"><Input.TextArea rows={2} /></Form.Item>
        <Button type="primary" htmlType="submit" block>保存</Button>
      </Form>
    </Drawer>
  );
}

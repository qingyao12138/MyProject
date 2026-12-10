/** API 资源类型（与后端 schemas 对应）。 */

export interface User {
  id: number;
  username: string;
  name: string;
  role: string;
  role_name?: string | null; // R15 角色显示名（自定义角色时不再是固定四选一）
  can_lead?: boolean; // R16 是否具备「带团队」权限（可作为分管主管）
  is_admin?: boolean; // R15 是否锁定管理员角色（me 下发）
  role_active?: boolean; // R15 角色是否启用
  is_active: boolean;
  permissions?: Record<string, string>; // R13 权限点（me 下发）
  scope_target_ids?: number[]; // R14 指定成员范围里的成员 id（me 下发，用于前端行级按钮判断）
  team_members?: { id: number; name: string; username: string; role: string }[]; // R14 分管销售
  scope_preference?: string | null; // R13 主管自助范围（null/self/team）
}

export interface Lead {
  id: number;
  name: string;
  source: string | null;
  status: string;
  phone: string | null;
  wechat: string | null; // R11：历史兼容，界面已弃用
  customer_type: string | null;
  main_business?: string | null; // R11 主营业务（转化带入客户）
  website?: string | null; // R11 官方网址
  address?: string | null; // R11 经营地址
  remark: string | null;
  converted_customer_id: number | null;
  owner_id: number;
  owner_name?: string | null;
  created_at: string;
  updated_at: string;
}

export interface Customer {
  id: number;
  name: string;
  source: string | null;
  industry: string | null;
  grade: string | null;
  status: string;
  customer_type: string;
  area: number | null;
  employee_count: number | null;
  wechat: string | null;
  phone: string | null;
  address: string | null;
  website?: string | null; // R11 官方网址（Base 对齐）
  profile_tags?: string[] | null; // R10 客户方特征画像（字典 customer_profile）
  main_business?: string | null; // R10 主营业务
  target_group?: string | null; // R10 面向群体
  owner_name?: string | null; // R11 拓单人名称（360 富化）
  created_by_name?: string | null;
  updated_by?: number | null; // R11 最后修改人 id
  updated_by_name?: string | null; // R11 最后修改人名称（360 富化）
  created_at?: string;
  updated_at?: string;
  remark: string | null;
  follow_count?: number; // R13 跟进列
  last_follow_at?: string | null;
  order_count?: number; // R13 订单列
  delivery_count?: number; // R13 交付列
  opp_amount?: number; // R13 进行中商机金额（合计）
  opp_amounts?: number[]; // R13 逐条商机金额（每条对应一条商机）
  order_nos?: string[]; // R13 订单编号（订单列展示）
  order_ids?: number[]; // R13 与编号配对的订单 id
  is_oem: boolean;
  owner_id: number;
  contacts?: { id: number; name: string; is_primary?: boolean }[] | null; // R13 列表直出联系人（可点击弹详情）
  contact_count?: number;
  open_opp_count?: number;
  total_amount?: number;
}

export interface Contact {
  id: number;
  customer_id: number;
  name: string;
  phone: string | null;
  wechat: string | null;
  title: string | null;
  role: string | null;
  dept?: string | null; // R10 部门（字典 contact_dept）
  gender?: string | null; // R11 性别 M=男 F=女
  profile_tags?: string[] | null; // R10 联系人特征画像（字典 contact_profile）
  extra_customer_ids?: number[] | null; // R11 辅助归属客户（多对多轻量实现）
  customer_names?: Record<string, string> | null; // R11 多归属客户名富化
  remark?: string | null; // R13 详情弹窗备注
  created_at?: string | null; // R13 详情弹窗创建日期
  updated_at?: string | null; // R13 详情弹窗修改日期
  created_by_name?: string | null; // R13 创建人（联系人表列）
  follow_count?: number; // R13 跟进次数
  last_follow_at?: string | null; // R13 最近跟进时间
  is_primary: boolean;
}

export interface Opportunity {
  id: number;
  name: string;
  customer_id: number;
  contact_id: number | null;
  stage: string;
  status: string;
  amount: number;
  win_rate: number | null;
  expected_date: string | null;
  next_action: string | null;
  lost_reason: string | null;
  competitors: string | null;
  product_ids?: number[] | null; // R11 意向产品多选（Base 商机类型）
  product_names?: string[] | null;
  customer_name?: string | null; // R13 关联客户
  owner_name?: string | null; // R13 商机人（创建人）
  priority?: string | null; // R13 优先程度（high/medium/low）
  actual_amount?: number | null; // R13 实际成交金额（手动/补录）
  actual_date?: string | null; // R13 实际成交日期
  order_id?: number | null; // R13 关联订单
  order_no?: string | null; // R13 关联订单编号
  remark: string | null;
  won_at: string | null;
  owner_id: number;
  created_at?: string | null; // 创建日期
  updated_at?: string | null; // 修改日期
}

export interface Activity {
  id: number;
  subject: string | null;
  method: string;
  content: string;
  checklist?: string[] | null; // R10 18 项推进清单（字典 comm_checklist）
  new_topics?: string[] | null; // R16 本轮新增话题（= 本条 − 该客户更早记录并集）
  rating_urgency?: string | null; // R10 六维评级 A/B/C
  rating_funding?: string | null;
  rating_decision?: string | null;
  rating_company?: string | null;
  rating_product?: string | null;
  rating_personal?: string | null;
  progress?: number; // R10 派生：跟单进度（勾选数/20）
  quality?: string | null; // R10 派生：跟单质量 A/B/C
  gate_hit?: boolean; // R10 转商机闸门命中
  strategy?: string | null; // R10 应对策略
  next_step?: string | null; // R11 下一步工作（Base 对齐）
  occurred_at: string;
  next_at: string | null;
  customer_id: number | null;
  customer_name?: string | null;
  contact_id: number | null;
  contact_ids?: number[] | null; // R11 沟通对象多选
  contact_names?: string[] | null; // R11 沟通对象名富化
  opportunity_id: number | null;
  owner_id: number;
  owner_name?: string | null; // R13 Base 跟进表「跟单人」
  created_at?: string;
  updated_at?: string | null; // R13 Base 跟进表「修改日期」
}

export interface DictOption {
  value: string;
  label: string;
  sort: number;
}

export interface Product {
  id: number;
  name: string;
  code: string;
  description: string | null;
  ptype: string;
  status: string;
  sale_price: number;
  cost_price: number;
  stock: number;
  order_ids?: number[] | null; // R13 关联订单
  order_nos?: string[] | null;
}

export interface OrderProduct {
  product_id: number;
  product_name: string | null;
  quantity: number;
  price: number | null;
}

export interface Order {
  id: number;
  order_no: string;
  opportunity_id: number | null;
  customer_id: number;
  customer_name?: string | null;
  contact_id: number | null;
  product_id: number;
  product_name?: string | null;
  products?: OrderProduct[]; // R11 多产品明细（首项=主产品）
  quantity: number;
  amount_before: number;
  amount_after: number;
  contract_amount?: number; // R10 合同总额
  received_amount?: number; // R10 收款金额
  receivable?: number; // R10 待收金额（=合同−收款，动态计算）
  order_date: string;
  // R19：订单状态字段已删除，收款事实看 pay_status
  pay_status: string;
  paid_at: string | null;
  owner_id: number;
  owner_name?: string | null; // 订单负责人（无关联商机时兼作赢单人）
  category?: string; // pioneer/repurchase（创建时自动判定）
  opportunity_name?: string | null; // R13 关联商机
  won_by_name?: string | null; // R13 赢单人
  won_at?: string | null; // R13 赢单日期
  delivery_id?: number | null; // R13 关联交付
  delivery_status?: string | null; // R13 交付状态
  contract_file?: string | null; // R13 合同附件文件名
  remark: string | null;
}

export interface DocNumberRule {
  id: number;
  doc_type: string;
  prefix: string;
  date_format: string;
  seq_start: number;
  current_seq: number;
  reset_rule: string;
  enabled: boolean;
  remark: string | null;
  sample?: string;
}

export interface Delivery {
  id: number;
  delivery_no: string;
  order_id: number;
  order_no?: string | null;
  customer_id: number;
  customer_name?: string | null;
  product_id: number;
  product_name?: string | null;
  quantity: number;
  deliver_date: string | null;
  status: string;
  stage?: string; // R10 10 段交付阶段（字典 delivery_stage）
  stage_label?: string | null; // R10 阶段中文
  submitter_id?: number | null; // R10 提单人（=订单创建人）
  submit_at?: string | null; // R10 提单日期
  accepted_at?: string | null; // R10 接单日期
  category: string;
  is_auto: boolean;
  owner_id: number;
  owner_name?: string | null; // R11 交付人/接单人姓名
  remark: string | null;
}

export interface AutomationRule {
  id: number;
  name: string;
  trigger: object;
  condition: object | null;
  action: object;
  is_builtin: boolean;
  is_active: boolean;
  remark: string | null;
  trigger_summary: string;
  action_summary: string;
}

export interface AutomationRun {
  id: number;
  rule_id: number;
  trigger_table: string;
  trigger_record_id: number;
  status: string;
  result: object | null;
  created_at: string;
}

export interface Notification {
  id: number;
  ntype: string;
  title: string;
  body: string | null;
  link: string | null;
  ref_id?: number | null; // R14：关联业务记录（团队申请 id），通知里可直接同意/拒绝
  is_read: boolean;
  created_at: string;
}

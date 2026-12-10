/** 路由：懒加载 + 登录守卫（04 §4）。 */

import { lazy, Suspense, useEffect } from "react";
import { BrowserRouter, Navigate, Route, Routes } from "react-router-dom";
import { message, Spin } from "antd";
import { useAuth } from "./stores/auth";
import { usePerms } from "./hooks/usePerms";
import Layout from "./pages/Layout";

const Login = lazy(() => import("./pages/Login"));
const Leads = lazy(() => import("./pages/Leads"));
const Customers = lazy(() => import("./pages/Customers"));
const Contacts = lazy(() => import("./pages/Contacts")); // R11 拓单阶段独立联系人页
const Opportunities = lazy(() => import("./pages/Opportunities"));
const Schedule = lazy(() => import("./pages/Schedule"));
const Orders = lazy(() => import("./pages/Orders"));
const Products = lazy(() => import("./pages/Products"));
const Deliveries = lazy(() => import("./pages/Deliveries"));
const Automation = lazy(() => import("./pages/Automation"));
const Analytics = lazy(() => import("./pages/Analytics"));
const ActionTemplates = lazy(() => import("./pages/ActionTemplates"));
const AuditLogs = lazy(() => import("./pages/AuditLogs"));
const SettingsNumbering = lazy(() => import("./pages/SettingsNumbering"));
const SettingsDicts = lazy(() => import("./pages/SettingsDicts"));
const Users = lazy(() => import("./pages/Users"));
const Roles = lazy(() => import("./pages/Roles"));
const Team = lazy(() => import("./pages/Team"));

function Guard({ children }: { children: React.ReactNode }) {
  const user = useAuth((s) => s.user);
  const loadFromStorage = useAuth((s) => s.loadFromStorage);
  useEffect(() => loadFromStorage(), []);
  if (!user && !localStorage.getItem("crm_user")) return <Navigate to="/login" replace />;
  return <>{children}</>;
}

/** R15 管理路由守卫：按权限点判断（角色可自定义后，不再用角色字符串白名单）。
 *  anyOf：任一权限点开启即放行（如团队页：带团队 或 可入队）。 */
function PermKeyGuard({ perm, anyOf, children }: { perm?: string; anyOf?: string[]; children: React.ReactNode }) {
  const user = useAuth((s) => s.user);
  const stored = user?.permissions ?? JSON.parse(localStorage.getItem("crm_user") || "{}").permissions;
  const role = user?.role ?? JSON.parse(localStorage.getItem("crm_user") || "{}").role;
  const { scopeOf } = usePerms(stored, role, user?.id);
  const denied = anyOf && anyOf.length > 0
    ? anyOf.every((k) => scopeOf(k) === "none")
    : scopeOf(perm || "") === "none";
  useEffect(() => {
    if (denied) message.warning("当前账号无权访问该页面");
  }, [denied]);
  if (denied) return <Navigate to="/customers" replace />;
  return <>{children}</>;
}

/** R13.5 模块读权限守卫：read=none 时页面内提示无权（不重定向，避免循环）。 */
function PermGuard({ module, children }: { module: string; children: React.ReactNode }) {
  const user = useAuth((s) => s.user);
  const stored = user?.permissions ?? JSON.parse(localStorage.getItem("crm_user") || "{}").permissions;
  const role = user?.role ?? JSON.parse(localStorage.getItem("crm_user") || "{}").role;
  const { scopeOf } = usePerms(stored, role, user?.id);
  if (scopeOf(`${module}.read`) === "none") {
    return (
      <div className="page" style={{ textAlign: "center", paddingTop: 80 }}>
        <h2>无权访问该模块</h2>
        <p>管理员未为您开通「{module}」的查看权限，如需使用请联系管理员。</p>
      </div>
    );
  }
  return <>{children}</>;
}

function NotFound() {
  return (
    <div className="page" style={{ textAlign: "center", paddingTop: 80 }}>
      <h2>404 页面不存在</h2>
      <p>请检查地址是否正确</p>
      <a href="/customers">返回客户列表</a>
    </div>
  );
}

export default function App() {
  return (
    <BrowserRouter>
      <Suspense fallback={<div className="page-loading"><Spin size="large" /></div>}>
        <Routes>
          <Route path="/login" element={<Login />} />
          <Route
            path="/"
            element={
              <Guard>
                <Layout />
              </Guard>
            }
          >
            <Route index element={<Navigate to="/customers" replace />} />
            <Route path="leads" element={<PermGuard module="leads"><Leads /></PermGuard>} />
            <Route path="customers" element={<PermGuard module="customers"><Customers /></PermGuard>} />
            {/* R11：独立客户详情页已废（全功能抽屉替代），旧链接兜底回列表 */}
            <Route path="customers/:id" element={<Navigate to="/customers" replace />} />
            <Route path="contacts" element={<PermGuard module="contacts"><Contacts /></PermGuard>} />
            <Route path="opportunities" element={<PermGuard module="opportunities"><Opportunities /></PermGuard>} />
            <Route path="activities/schedule" element={<PermGuard module="activities"><Schedule /></PermGuard>} />
            <Route path="orders" element={<PermGuard module="orders"><Orders /></PermGuard>} />
            <Route path="products" element={<PermGuard module="products"><Products /></PermGuard>} />
            <Route path="deliveries" element={<PermGuard module="deliveries"><Deliveries /></PermGuard>} />
            <Route path="analytics" element={<PermGuard module="dashboard"><Analytics /></PermGuard>} />
            <Route path="action-templates" element={<ActionTemplates />} />
            {/* R14：主管邀请成员 / 成员申请离队（双方确认）；R16 改按团队权限点放行 */}
            <Route
              path="team"
              element={<PermKeyGuard anyOf={["team.lead", "team.join"]}><Team /></PermKeyGuard>}
            />
            {/* 黑盒 BUG-016：与后端权限矩阵统一（审计按 audit.read 控制） */}
            <Route
              path="audit-logs"
              element={<PermKeyGuard perm="audit.read"><AuditLogs /></PermKeyGuard>}
            />
            <Route
              path="settings/numbering"
              element={<PermKeyGuard perm="numbering.manage"><SettingsNumbering /></PermKeyGuard>}
            />
            <Route
              path="settings/dicts"
              element={<PermKeyGuard perm="dicts.manage"><SettingsDicts /></PermKeyGuard>}
            />
            <Route
              path="settings/users"
              element={<PermKeyGuard perm="users.manage"><Users /></PermKeyGuard>}
            />
            {/* R15：角色模板管理（仅 permissions.manage） */}
            <Route
              path="roles"
              element={<PermKeyGuard perm="permissions.manage"><Roles /></PermKeyGuard>}
            />
            <Route
              path="automation"
              element={<PermKeyGuard perm="automation.manage"><Automation /></PermKeyGuard>}
            />
          </Route>
          <Route path="*" element={<NotFound />} />
        </Routes>
      </Suspense>
    </BrowserRouter>
  );
}

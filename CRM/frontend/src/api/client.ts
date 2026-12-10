/** axios 实例 + 拦截器：token 注入、401 静默续期、失败跳登录（04 §4）。 */

import axios from "axios";

export const TOKEN_KEY = "crm_access_token";
export const REFRESH_KEY = "crm_refresh_token";
export const USER_KEY = "crm_user";

export const client = axios.create({ baseURL: "/api/v1", timeout: 15000 });

client.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY);
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

function forceLogout() {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(REFRESH_KEY);
  localStorage.removeItem(USER_KEY);
  if (!location.pathname.startsWith("/login")) {
    // 黑盒 BUG-106：toast 会随页面卸载丢失——改为带标记跳转，由登录页展示过期提示
    location.href = "/login?expired=1";
  }
}

// 黑盒 R5 缺陷L：access token 30 分钟过期，填写中的表单会随跳转丢失。
// 过期时先用 refresh_token 静默换新并重放原请求（7 天有效期内无感续期），
// 仅当刷新也失败（refresh 过期/被吊销）才强制登出。
let refreshing: Promise<boolean> | null = null;

async function tryRefresh(): Promise<boolean> {
  const refreshToken = localStorage.getItem(REFRESH_KEY);
  if (!refreshToken) return false;
  try {
    // 用裸 axios 避免走本实例的请求拦截器（旧 access 注入无意义且可能干扰）
    const { data } = await axios.post("/api/v1/auth/refresh", {
      refresh_token: refreshToken,
    });
    if (!data?.access_token) return false;
    localStorage.setItem(TOKEN_KEY, data.access_token);
    if (data.refresh_token) localStorage.setItem(REFRESH_KEY, data.refresh_token);
    return true;
  } catch {
    return false;
  }
}

client.interceptors.response.use(
  (resp) => resp,
  async (error) => {
    const original = error.config;
    const is401 = error.response?.status === 401;
    // 登录/刷新接口自身的 401 不重试，避免死循环
    const isAuthEndpoint = original?.url?.includes("/auth/login") || original?.url?.includes("/auth/refresh");

    if (is401 && !isAuthEndpoint && original && !original._retried) {
      refreshing = refreshing ?? tryRefresh().finally(() => {
        refreshing = null;
      });
      const ok = await refreshing;
      if (ok) {
        original._retried = true;
        original.headers = { ...original.headers, Authorization: `Bearer ${localStorage.getItem(TOKEN_KEY)}` };
        return client.request(original);
      }
    }

    if (is401) forceLogout();
    return Promise.reject(error);
  },
);

export interface Page<T> {
  items: T[];
  total: number;
  page: number;
  page_size: number;
}

export function errMsg(e: unknown): string {
  if (axios.isAxiosError(e)) {
    const data = e.response?.data as { message?: string; detail?: unknown };
    if (data?.message) return data.message;
    // FastAPI 422 校验错误：detail 是数组，拼出可读原因
    if (Array.isArray(data?.detail)) {
      const msg = (data.detail as { msg?: string }[]).map((d) => d.msg).filter(Boolean).join("；");
      if (msg) return msg;
    }
    if (typeof data?.detail === "string") return data.detail;
    return e.message;
  }
  return String(e);
}

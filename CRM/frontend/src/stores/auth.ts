/** auth / dict 全局状态（04 §4：zustand 三块 store）。 */

import { create } from "zustand";
import { client, REFRESH_KEY, TOKEN_KEY, USER_KEY } from "../api/client";
import type { DictOption, User } from "../api/types";

interface AuthState {
  user: User | null;
  login: (username: string, password: string) => Promise<void>;
  logout: () => void;
  loadFromStorage: () => void;
  refreshMe: () => Promise<void>;
}

export const useAuth = create<AuthState>((set, get) => ({
  user: null,
  login: async (username, password) => {
    const { data } = await client.post("/auth/login", { username, password });
    localStorage.setItem(TOKEN_KEY, data.access_token);
    localStorage.setItem(REFRESH_KEY, data.refresh_token);
    const me = await client.get("/auth/me");
    localStorage.setItem(USER_KEY, JSON.stringify(me.data));
    set({ user: me.data });
  },
  logout: () => {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(REFRESH_KEY);
    localStorage.removeItem(USER_KEY);
    set({ user: null });
  },
  loadFromStorage: () => {
    const raw = localStorage.getItem(USER_KEY);
    if (raw) set({ user: JSON.parse(raw) as User });
    // R14：本地缓存的权限点可能已被管理员改动——进站时静默重拉一次，
    // 保证「改完权限刷新页面即生效」，不用退出重登（服务端本就已生效）。
    void get().refreshMe();
  },
  refreshMe: async () => {
    if (!localStorage.getItem(TOKEN_KEY)) return;
    try {
      const me = await client.get("/auth/me");
      localStorage.setItem(USER_KEY, JSON.stringify(me.data));
      set({ user: me.data });
    } catch {
      // 静默失败：保持缓存可用；401 的续期/登出由 client 拦截器统一处理
    }
  },
}));

interface DictState {
  dicts: Record<string, DictOption[]>;
  loaded: boolean;
  load: () => Promise<void>;
  options: (dictType: string) => DictOption[];
}

export const useDict = create<DictState>((set, get) => ({
  dicts: {},
  loaded: false,
  load: async () => {
    if (get().loaded) return;
    const { data } = await client.get("/dicts");
    set({ dicts: data, loaded: true });
  },
  options: (dictType) => get().dicts[dictType] || [],
}));

/** R14 全局错误边界：
 * 1) 系统更新后，开着的旧页面懒加载新版本已不存在的 JS 块 → 404 →
 *    React 整树卸载 = 白屏。捕获该类错误后自动整页刷新一次拉最新版（60s 防循环）。
 * 2) 其他渲染错误显示友好提示 + 手动刷新按钮，不再无声白屏。 */

import { Component, type ReactNode } from "react";

const RELOAD_KEY = "crm_chunk_reload_at";

const CHUNK_ERR_RE =
  /dynamically imported module|Importing a module script|Loading chunk \d+ failed|Failed to fetch|error loading dynamically imported/i;

export class ErrorBoundary extends Component<{ children: ReactNode }, { error: Error | null }> {
  state = { error: null as Error | null };

  static getDerivedStateFromError(error: Error) {
    return { error };
  }

  componentDidCatch(error: Error) {
    const msg = String((error as Error & { message?: string })?.message || error);
    if (!CHUNK_ERR_RE.test(msg)) return;
    const last = Number(sessionStorage.getItem(RELOAD_KEY) || 0);
    if (Date.now() - last > 60000) {
      sessionStorage.setItem(RELOAD_KEY, String(Date.now()));
      window.location.reload();
    }
  }

  render() {
    if (!this.state.error) return this.props.children;
    return (
      <div style={{ padding: "80px 24px", textAlign: "center" }}>
        <h2 style={{ marginBottom: 8 }}>页面出了点问题</h2>
        <p style={{ color: "#888", marginBottom: 24 }}>
          多半是系统刚更新过，当前页面已过期——点下面的按钮即可恢复。
        </p>
        <button
          onClick={() => window.location.reload()}
          style={{ padding: "8px 28px", borderRadius: 8, border: "1px solid #1677ff", color: "#1677ff", background: "#fff", cursor: "pointer" }}
        >
          刷新页面
        </button>
        <p style={{ color: "#bbb", fontSize: 12, marginTop: 28, wordBreak: "break-all" }}>
          {String(this.state.error.message || this.state.error).slice(0, 200)}
        </p>
      </div>
    );
  }
}

import { SettingOutlined } from "@ant-design/icons";
/** R13 表格列设置（Base 对齐，全列表页共享）：
 * 表头右键 → 冻结到此列 / 取消冻结 / 隐藏此列；
 * 工具栏「列设置」面板 → 冻结列数调节 + 列显隐复选 + 恢复默认。
 * 每页独立 localStorage 存档（crm.cols.<pageKey>），刷新后保留。
 */

import { useCallback, useEffect, useRef, useState, type CSSProperties, type MouseEventHandler } from "react";
import { Button, Checkbox, Popover, Select, Space, Typography } from "antd";

type AnyColumn = Record<string, unknown> & { title?: unknown; dataIndex?: unknown; key?: unknown; fixed?: unknown };
type ColsState = { hidden: string[]; fixedCount: number };

const colKey = (c: AnyColumn) => String(c.dataIndex ?? c.key ?? c.title ?? "");

export function useColumnSettings<C extends AnyColumn>(pageKey: string, baseColumns: C[]): {
  columns: C[];
  onHeaderContextMenu: MouseEventHandler<HTMLDivElement>;
  panel: React.ReactNode;
} {
  const storageKey = `crm.cols.${pageKey}`;
  // 默认冻结数 = 首次定义里自带 fixed left 的列数（仅 mount 时算一次）
  const defaultsRef = useRef<{ hidden: string[]; fixedCount: number } | null>(null);
  if (!defaultsRef.current) {
    defaultsRef.current = {
      hidden: [],
      fixedCount: baseColumns.filter((c) => c.fixed === "left" || c.fixed === true).length,
    };
  }
  const defaults = defaultsRef.current;

  const [state, setState] = useState<ColsState>(defaults);
  const [menu, setMenu] = useState<{ x: number; y: number; colIndex: number } | null>(null);
  const [panelOpen, setPanelOpen] = useState(false);

  useEffect(() => {
    try {
      const raw = localStorage.getItem(storageKey);
      if (raw) setState({ ...defaults, ...JSON.parse(raw) });
    } catch {
      /* 存档损坏则用默认 */
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [storageKey]);

  const save = useCallback(
    (next: ColsState) => {
      // 兜底：不允许把列全部隐藏
      const allKeys = baseColumns.map(colKey);
      if (allKeys.every((k) => next.hidden.includes(k))) return;
      setState(next);
      try {
        localStorage.setItem(storageKey, JSON.stringify(next));
      } catch {
        /* 私密模式等写入失败不阻断 */
      }
    },
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [storageKey],
  );

  const columns = (() => {
    const visible = baseColumns.filter((c) => !state.hidden.includes(colKey(c)));
    const n = Math.min(state.fixedCount, Math.max(visible.length - 1, 0));
    return visible.map((c, i) => {
      if (i < n) return { ...c, fixed: "left" as const };
      if (c.fixed === "left" || c.fixed === true) return { ...c, fixed: undefined };
      return c;
    });
  })();

  const visibleKeys = baseColumns.filter((c) => !state.hidden.includes(colKey(c))).map(colKey);

  const onHeaderContextMenu: MouseEventHandler<HTMLDivElement> = (e) => {
    const th = (e.target as HTMLElement).closest("th");
    if (!th || !th.parentElement) {
      setMenu(null);
      return;
    }
    e.preventDefault();
    const idx = Array.from(th.parentElement.children).indexOf(th);
    if (idx >= 0) setMenu({ x: e.clientX, y: e.clientY, colIndex: idx });
  };

  const hideVisible = (idx: number) => {
    const key = visibleKeys[idx];
    if (key == null) return;
    save({ ...state, hidden: [...state.hidden, key] });
    setMenu(null);
  };

  const menuItemStyle: CSSProperties = { padding: "6px 12px", cursor: "pointer", fontSize: 13, borderRadius: 6 };
  const menuNode = menu ? (
    <>
      <div
        style={{ position: "fixed", inset: 0, zIndex: 1000 }}
        onClick={() => setMenu(null)}
        onContextMenu={(ev) => { ev.preventDefault(); setMenu(null); }}
      />
      <div
        style={{
          position: "fixed", left: menu.x, top: menu.y, zIndex: 1001,
          background: "#fff", borderRadius: 8, boxShadow: "0 6px 16px rgba(0,0,0,.12)", padding: 4, minWidth: 132,
        }}
      >
        <div style={menuItemStyle} onClick={() => { save({ ...state, fixedCount: menu.colIndex + 1 }); setMenu(null); }} onMouseEnter={(e) => (e.currentTarget.style.background = "#f5f6f8")} onMouseLeave={(e) => (e.currentTarget.style.background = "transparent")}>冻结到此列</div>
        <div style={menuItemStyle} onClick={() => { save({ ...state, fixedCount: 0 }); setMenu(null); }} onMouseEnter={(e) => (e.currentTarget.style.background = "#f5f6f8")} onMouseLeave={(e) => (e.currentTarget.style.background = "transparent")}>取消冻结</div>
        <div style={menuItemStyle} onClick={() => hideVisible(menu.colIndex)} onMouseEnter={(e) => (e.currentTarget.style.background = "#f5f6f8")} onMouseLeave={(e) => (e.currentTarget.style.background = "transparent")}>隐藏此列</div>
      </div>
    </>
  ) : null;

  const panel = (
    <>
      <Popover
        trigger="click" placement="bottomRight" open={panelOpen} onOpenChange={setPanelOpen}
        content={
          <div style={{ maxWidth: 260 }}>
            <Typography.Text type="secondary" style={{ fontSize: 12 }}>冻结列（左侧固定）</Typography.Text>
            <Select
              size="small" style={{ width: "100%", marginTop: 4, marginBottom: 10 }}
              value={state.fixedCount}
              onChange={(v) => save({ ...state, fixedCount: v })}
              options={Array.from({ length: Math.max(baseColumns.length - 1, 1) }, (_, i) => ({
                value: i,
                label: i === 0 ? "不冻结" : `冻结前 ${i} 列`,
              }))}
            />
            <Typography.Text type="secondary" style={{ fontSize: 12 }}>显示列</Typography.Text>
            <Checkbox.Group
              style={{ display: "flex", flexDirection: "column", gap: 4, marginTop: 4 }}
              value={baseColumns.map(colKey).filter((k) => !state.hidden.includes(k))}
              onChange={(checked) => {
                const hidden = baseColumns.map(colKey).filter((k) => !checked.includes(k));
                save({ ...state, hidden });
              }}
              options={baseColumns.map((c) => ({ value: colKey(c), label: String(c.title ?? colKey(c)) }))}
            />
            <Space style={{ marginTop: 10 }}>
              <Typography.Link onClick={() => save(defaults)}>恢复默认</Typography.Link>
            </Space>
          </div>
        }
      >
        <Button size="small" icon={<SettingOutlined />}>列设置</Button>
      </Popover>
      {menuNode}
    </>
  );

  return { columns, onHeaderContextMenu, panel };
}

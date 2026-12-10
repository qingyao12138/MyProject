/** 移动端卡片列表：窄屏下替代 Table 的卡片渲染（04 §3.6 响应式）。 */

import type { ReactNode } from "react";

export function MobileCards<T>({
  items,
  renderItem,
}: {
  items: T[];
  renderItem: (item: T) => ReactNode;
}) {
  return (
    <div>
      {items.map((item, i) => (
        <div className="mobile-card" key={i}>
          {renderItem(item)}
        </div>
      ))}
      {items.length === 0 && <div className="mobile-empty">暂无数据</div>}
    </div>
  );
}

/** 截断长文本：悬停即看全文、点击固定（虚线下划线暗示可点）。全站复用。
 * R14：弹层强制挂 body + 高 z-index，避免被表格固定列（sticky 操作列）遮挡压窄。 */

import { Popover } from "antd";

export function EllipText({ text }: { text: string }) {
  return (
    <Popover
      content={<div style={{ maxHeight: 300, overflowY: "auto", wordBreak: "break-all" }}>{text}</div>}
      trigger={["hover", "click"]}
      placement="topLeft"
      overlayStyle={{ maxWidth: 460, wordBreak: "break-all" }}
      getPopupContainer={() => document.body}
      zIndex={1200}
    >
      <span className="ellip-hint">{text}</span>
    </Popover>
  );
}

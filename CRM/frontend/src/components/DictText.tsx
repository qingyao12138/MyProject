/** 字典标签渲染：存储值 → 显示值（如 referral → 转介绍），查不到回退原值。 */

import { useEffect } from "react";
import { useDict } from "../stores/auth";

export function DictText({ type, value }: { type: string; value?: string | null }) {
  const { options, load } = useDict();
  useEffect(() => {
    void load();
  }, [load]);
  if (value == null || value === "") return <>-</>;
  const label = options(type).find((o) => o.value === value)?.label;
  return <>{label ?? value}</>;
}

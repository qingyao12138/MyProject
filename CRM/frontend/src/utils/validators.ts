/** 共享表单校验规则（黑盒 LEAD-01/CUST-01/ORD-01/PROD-01/PROD-02/OPP-01）。
 *
 * 与后端 app/services/validators.py 保持同一套口径：
 * 电话支持手机号 / 座机（可含分机） / 400-800 号码；金额、库存不允许负数静默归零。
 */

import type { Rule } from "antd/es/form";

export const PHONE_PATTERN =
  /^(?:1[3-9]\d{9}|0\d{2,3}-?\d{7,8}(-\d{1,5})?|[48]00-?\d{3,4}-?\d{3,4})$/;

export const PHONE_MESSAGE = "电话格式不正确（支持手机号、座机（可含分机）、400/800 号码）";

export function phoneRule(required = false): Rule[] {
  return [
    { required, message: "请填写电话" },
    {
      validator: (_: unknown, v: string | undefined | null) => {
        if (!v || !v.trim()) return Promise.resolve();
        if (PHONE_PATTERN.test(v.trim())) return Promise.resolve();
        return Promise.reject(new Error(PHONE_MESSAGE));
      },
    },
  ];
}

/** 金额必须为不小于 0 的数字（负数不再被输入框静默归零，而是明确报错）。 */
export function nonNegativeRule(label: string): Rule[] {
  return [
    {
      validator: (_: unknown, v: number | null | undefined) => {
        if (v == null) return Promise.resolve();
        if (Number.isNaN(v) || v < 0) return Promise.reject(new Error(`${label}不能为负数`));
        return Promise.resolve();
      },
    },
  ];
}

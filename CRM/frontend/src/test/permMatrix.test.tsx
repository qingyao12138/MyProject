/** R15 权限矩阵组件用例（角色配置与个人配置共用）。 */

import { describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, within } from "@testing-library/react";
import { PermMatrix, PERM_MODULES } from "../components/PermMatrix";

function group(container: HTMLElement, mod: string): HTMLElement {
  const el = container.querySelector(`[data-mod="${mod}"]`);
  if (!el) throw new Error(`module ${mod} not rendered`);
  return el as HTMLElement;
}

describe("PermMatrix", () => {
  it("渲染全部模块分组", () => {
    render(<PermMatrix perms={{}} onChange={() => {}} />);
    for (const g of PERM_MODULES) {
      expect(screen.getAllByText(g.label).length).toBeGreaterThan(0);
    }
  });

  it("开启动作时继承本组生效范围", () => {
    const onChange = vi.fn();
    const { container } = render(
      <PermMatrix perms={{ "customers.read": "team" }} onChange={onChange} />,
    );
    const g = group(container, "customers");
    fireEvent.click(within(g).getByText("新建"));
    expect(onChange).toHaveBeenCalledWith("customers.create", "team");
  });

  it("已开启的动作再点一次写 none", () => {
    const onChange = vi.fn();
    const { container } = render(
      <PermMatrix perms={{ "customers.read": "all", "customers.update": "all" }} onChange={onChange} />,
    );
    const g = group(container, "customers");
    fireEvent.click(within(g).getByText(/编辑/));
    expect(onChange).toHaveBeenCalledWith("customers.update", "none");
  });

  it("readOnly 时动作按钮禁用", () => {
    const { container } = render(
      <PermMatrix perms={{ "customers.read": "all" }} onChange={() => {}} readOnly />,
    );
    const g = group(container, "customers");
    const btn = within(g).getByText("新建").closest("button") as HTMLButtonElement;
    expect(btn.disabled).toBe(true);
  });

  it("角色模式隐藏「指定成员」范围选项", () => {
    const { container } = render(
      <PermMatrix perms={{ "customers.read": "team" }} onChange={() => {}} allowCustom={false} />,
    );
    const g = group(container, "customers");
    expect(within(g).queryByText("指定成员")).toBeNull();
  });

  it("团队模块为纯开关：勾选「带团队」写 all，无生效范围下拉", () => {
    const onChange = vi.fn();
    const { container } = render(<PermMatrix perms={{}} onChange={onChange} />);
    const g = group(container, "team");
    expect(within(g).queryByText("生效范围")).toBeNull();
    fireEvent.click(within(g).getByText(/带团队/));
    expect(onChange).toHaveBeenCalledWith("team.lead", "all");
  });
});

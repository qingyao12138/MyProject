/** 组件渲染用例（jsdom）。 */

import { beforeEach, describe, expect, it } from "vitest";
import { render, screen } from "@testing-library/react";
import { MobileCards } from "../components/MobileCards";
import { useIsMobile } from "../hooks/useIsMobile";

describe("MobileCards", () => {
  it("渲染全部条目", () => {
    render(
      <MobileCards
        items={[{ name: "甲" }, { name: "乙" }, { name: "丙" }]}
        renderItem={(it) => <div>{it.name}</div>}
      />,
    );
    expect(screen.getByText("甲")).toBeTruthy();
    expect(screen.getByText("丙")).toBeTruthy();
  });

  it("空列表显示空态", () => {
    render(<MobileCards items={[]} renderItem={() => null} />);
    expect(screen.getByText("暂无数据")).toBeTruthy();
  });

  it("renderItem 对每条各执行一次", () => {
    let calls = 0;
    render(
      <MobileCards items={[1, 2]} renderItem={() => { calls += 1; return null; }} />,
    );
    expect(calls).toBe(2);
  });
});

describe("useIsMobile", () => {
  beforeEach(() => {
    // setup 里 matchMedia 默认 matches=false → 桌面
  });

  it("宽屏下返回 false", () => {
    let result: boolean | undefined;
    function Probe() {
      result = useIsMobile();
      return null;
    }
    render(<Probe />);
    expect(result).toBe(false);
  });
});

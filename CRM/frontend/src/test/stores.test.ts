/** stores / client 纯逻辑用例（P5 验收 4：前端 vitest ≥ 10）。 */

import { beforeEach, describe, expect, it, vi } from "vitest";
import { errMsg, TOKEN_KEY, USER_KEY } from "../api/client";
import { useAuth, useDict } from "../stores/auth";

vi.mock("../api/client", async () => {
  const actual = await vi.importActual<typeof import("../api/client")>("../api/client");
  return {
    ...actual,
    client: {
      post: vi.fn().mockResolvedValue({ data: { access_token: "a", refresh_token: "r" } }),
      get: vi.fn().mockResolvedValue({ data: { id: 1, name: "测试", role: "sales" } }),
    },
  };
});

describe("errMsg", () => {
  it("提取 axios 错误的业务 message", () => {
    const err = { isAxiosError: true, response: { data: { message: "订单已支付" } }, message: "x" };
    expect(errMsg(err)).toBe("订单已支付");
  });

  it("无响应体时回退 error.message", () => {
    const err = { isAxiosError: true, message: "Network Error" };
    expect(errMsg(err)).toBe("Network Error");
  });

  it("非 axios 错误转字符串", () => {
    expect(errMsg(new Error("boom"))).toContain("boom");
  });

  it("解析 FastAPI 422 detail 数组为可读信息", () => {
    const err = {
      isAxiosError: true,
      response: {
        data: {
          detail: [
            { type: "string_too_short", loc: ["body", "password"], msg: "String should have at least 8 characters" },
          ],
        },
      },
      message: "Request failed with status code 422",
    };
    expect(errMsg(err)).toContain("at least 8 characters");
    expect(errMsg(err)).not.toContain("Request failed");
  });
});

describe("useAuth store", () => {
  beforeEach(() => {
    localStorage.clear();
    useAuth.setState({ user: null });
  });

  it("login 成功后置 user 并写 token", async () => {
    await useAuth.getState().login("u", "p");
    expect(useAuth.getState().user?.name).toBe("测试");
    expect(localStorage.getItem(TOKEN_KEY)).toBe("a");
    expect(localStorage.getItem(USER_KEY)).toContain("测试");
  });

  it("logout 清空 user 与本地存储", async () => {
    await useAuth.getState().login("u", "p");
    useAuth.getState().logout();
    expect(useAuth.getState().user).toBeNull();
    expect(localStorage.getItem(TOKEN_KEY)).toBeNull();
    expect(localStorage.getItem(USER_KEY)).toBeNull();
  });

  it("loadFromStorage 恢复会话", () => {
    localStorage.setItem(USER_KEY, JSON.stringify({ id: 2, name: "恢复", role: "admin" }));
    useAuth.getState().loadFromStorage();
    expect(useAuth.getState().user?.name).toBe("恢复");
  });
});

describe("useDict store", () => {
  it("load 后 options 按类型取值", async () => {
    const { client } = await import("../api/client");
    (client.get as ReturnType<typeof vi.fn>).mockResolvedValueOnce({
      data: { opp_stage: [{ value: "quote", label: "报价", sort: 0 }] },
    });
    await useDict.getState().load();
    expect(useDict.getState().options("opp_stage")[0].label).toBe("报价");
    expect(useDict.getState().options("unknown")).toEqual([]);
  });

  it("已加载后不重复请求", async () => {
    const { client } = await import("../api/client");
    (client.get as ReturnType<typeof vi.fn>).mockClear();
    useDict.setState({ loaded: true });
    await useDict.getState().load();
    expect(client.get).not.toHaveBeenCalled();
    useDict.setState({ loaded: false });
  });
});

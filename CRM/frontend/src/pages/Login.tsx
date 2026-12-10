/**
 * 登录页：整幅实景照片 + 居中玻璃卡片（2026-12 改版）。
 *
 * 视觉：照片由 assets/login-bg.jpg 打包进来，压暗层与入场动效都在 styles.css 的 .auth* 里。
 * 逻辑不变：已登录直接回首页；?expired=1 给过期提示；登录成功回首页。
 */

import { useEffect, useState } from "react";
import { Button, Form, Input, message } from "antd";
import { useNavigate } from "react-router-dom";
import { errMsg, TOKEN_KEY } from "../api/client";
import { useAuth } from "../stores/auth";
import loginBg from "../assets/login-bg.jpg";

export default function Login() {
  const navigate = useNavigate();
  const login = useAuth((s) => s.login);
  const [loading, setLoading] = useState(false);

  // 黑盒 LOGIN-02：已登录态访问 /login 直接回客户列表（根路径重定向），换账号请先退出登录
  useEffect(() => {
    if (localStorage.getItem(TOKEN_KEY)) navigate("/", { replace: true });
  }, [navigate]);

  // 黑盒 BUG-106：会话过期跳转而来时给出明确提示（原 toast 随页面卸载丢失）
  useEffect(() => {
    const params = new URLSearchParams(window.location.search);
    if (params.get("expired")) {
      message.warning("登录已过期，请重新登录");
      window.history.replaceState({}, "", "/login");
    }
  }, []);

  const onFinish = async (values: { username: string; password: string }) => {
    setLoading(true);
    try {
      await login(values.username, values.password);
      navigate("/");
    } catch (e) {
      message.error(errMsg(e));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="auth">
      <div className="auth-bg" style={{ backgroundImage: `url(${loginBg})` }} aria-hidden="true" />
      <div className="auth-scrim" aria-hidden="true" />

      <section className="auth-card">
        <h2>登录</h2>
        <p className="auth-sub">线索、客户、商机、订单与交付，同一条链路。</p>
        <div className="auth-divider" />

        <Form layout="vertical" requiredMark={false} onFinish={onFinish}>
          <Form.Item label="用户名" name="username" rules={[{ required: true, message: "请输入用户名" }]}>
            <Input placeholder="请输入用户名" autoComplete="username" autoFocus />
          </Form.Item>
          <Form.Item label="密码" name="password" rules={[{ required: true, message: "请输入密码" }]}>
            <Input.Password placeholder="请输入密码" autoComplete="current-password" />
          </Form.Item>
          <Button type="primary" htmlType="submit" block loading={loading}>
            登 录
          </Button>
        </Form>

        <p className="auth-foot">忘记密码请联系管理员重置</p>
      </section>

      <div className="auth-legal">
        <span>仅限授权人员访问</span>
        <span>v1.0</span>
      </div>
    </div>
  );
}

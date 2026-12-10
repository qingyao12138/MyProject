import React from "react";
import ReactDOM from "react-dom/client";
import { ConfigProvider, message } from "antd";
import zhCN from "antd/locale/zh_CN";
import App from "./App";
import { ErrorBoundary } from "./components/ErrorBoundary";
import { appTheme } from "./theme";
import "./styles.css";

// 黑盒 LOGIN-01：同类提示只保留最新一条，连续输错不再堆叠
message.config({ maxCount: 1 });

ReactDOM.createRoot(document.getElementById("root")!).render(
  <React.StrictMode>
    <ErrorBoundary>
      <ConfigProvider locale={zhCN} theme={appTheme}>
        <App />
      </ConfigProvider>
    </ErrorBoundary>
  </React.StrictMode>,
);

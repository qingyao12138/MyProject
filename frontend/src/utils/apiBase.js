/**
 * 后端接口基址，全局唯一来源。
 *
 * - 本地开发（`npm run dev`）：不设 VITE_API_BASE，默认直连 8080 端口，行为和以前一致；
 * - Docker 部署：构建时注入 VITE_API_BASE=/api，由 nginx 反代到 backend 容器。
 *   浏览器只认一个地址，既没有跨域，SSE 也不会因为跨源被中间层掐断。
 *
 * 手动在宿主机 `npm run build` 再拷进容器时，<b>必须带上这个变量</b>：
 * <pre>VITE_API_BASE=/api npm run build</pre>
 * 漏了会退回下面的 8080 兜底，线上就变成跨域请求（预检被拦，页面报 "Failed to fetch"），
 * 而本地 `npm run dev` 一切正常，极难往这个方向想。
 */
export const API_BASE = import.meta.env.VITE_API_BASE || 'http://localhost:8080/api'

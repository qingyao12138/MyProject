# 前端镜像：Node 构建 + Nginx 托管，目标机不需要装 Node
FROM node:22-alpine AS build
WORKDIR /app

# 国内镜像源，npm install 快很多
RUN npm config set registry https://registry.npmmirror.com

COPY package.json package-lock.json ./
RUN npm ci

COPY . .
# 相对路径 /api，由 nginx 反代到后端容器。
# 这样浏览器只认一个地址，SSE 也没有跨域与混合内容的问题。
ARG VITE_API_BASE=/api
ENV VITE_API_BASE=$VITE_API_BASE
RUN npm run build

FROM nginx:alpine
# 用模板目录让官方镜像启动时 envsubst 注入 ${PROXY_SECRET}；
# 先删掉镜像自带的 default.conf，避免两个 server 抢 80 端口
RUN rm -f /etc/nginx/conf.d/default.conf
COPY nginx.conf /etc/nginx/templates/default.conf.template
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80

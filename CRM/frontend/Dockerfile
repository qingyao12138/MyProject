# crm-geo 前端镜像：构建 + nginx 托管
# 构建上下文为 docs/ 根目录（见 deploy/docker-compose.yml）
FROM node:22-alpine AS build
WORKDIR /src
COPY frontend/package.json ./
RUN npm install
COPY frontend/ .
RUN npm run build

FROM nginx:1.27-alpine
COPY --from=build /src/dist /usr/share/nginx/html
COPY deploy/nginx.conf /etc/nginx/conf.d/default.conf
EXPOSE 80

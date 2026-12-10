# 上线部署手册（针对 ecm-5b08 服务器，2026-10-08）

## 端口结论（基于服务器 `ss -tuln` 实测）

| 项目端口 | 宿主机占用 | 说明 |
|---|---|---|
| **18080（WEB_PORT，原默认 8080 已改）** | **空闲 ✓** | 整套系统对宿主机**只占用这一个端口**（web 容器 80 → 宿主机 18080）。选 18080：服务器空闲且贴合已有 18081-18093 服务编号习惯 |
| MySQL 3306 | 已被占用 | **无冲突**：compose 的 MySQL 只在容器内网，不发布宿主机端口 |
| API 8000 | 已被占用 | **无冲突**：api 容器不发布端口，仅容器内网，由 web 反代 |
| 80 | 已被占用（疑似已有 nginx） | 不动它；如需域名/HTTPS 访问，在已有 nginx 上加 vhost 反代 `127.0.0.1:18080`（见第 7 步） |
| 8080 | 空闲但未采用 | 常被扫描器盯上，且为你本机开发端口，改为 18080 避免混淆 |

## 1. 安装 Docker（已装跳过）

```bash
docker --version || curl -fsSL https://get.docker.com | sh
systemctl enable --now docker
```

国内服务器如拉镜像慢，配置加速器（阿里云控制台可获取专属地址）：
```bash
mkdir -p /etc/docker && cat > /etc/docker/daemon.json <<'EOF'
{ "registry-mirrors": ["https://<你的加速器地址>"] }
EOF
systemctl restart docker
```

## 2. 上传代码包并解压

本机已打包 `crm-deploy-20261008.tar.gz`（含截至第四轮整改的全部代码）：

```bash
# 本机执行（Windows Git Bash）
scp /e/拙见/CRM/crm-deploy-20261008.tar.gz root@<服务器IP>:/opt/

# 服务器执行
mkdir -p /opt/crm && tar xzf /opt/crm-deploy-20261008.tar.gz -C /opt/crm
cd /opt/crm/deploy
```

## 3. 配置环境变量（必做）

```bash
cd /opt/crm/deploy
cp .env.example .env
# 生成随机密钥
python3 -c "import secrets;print('SECRET_KEY='+secrets.token_urlsafe(48))" 2>/dev/null \
  || openssl rand -base64 48 | tr -d '\n' && echo
```

编辑 `.env`：
```ini
MYSQL_ROOT_PASSWORD=<改掉默认值>
MYSQL_PASSWORD=<改掉默认值>
SECRET_KEY=<上面生成的随机串>
ADMIN_USERNAME=admin
ADMIN_PASSWORD=<初始管理员密码,≥8位,上线后立即在界面改掉>
WEB_PORT=18080
```

## 4. 构建并启动

```bash
docker compose build        # 首次约 3-10 分钟（拉 node/python/nginx/mysql 镜像 + npm install）
docker compose up -d
docker compose ps           # 三个容器均 Up，crm-mysql 显示 healthy
```

启动时自动完成：建库迁移（alembic）→ 种子数据（字典/编号规则/内置自动化/管理员账号）。

## 5. 放行端口

```bash
# firewalld
firewall-cmd --permanent --add-port=18080/tcp && firewall-cmd --reload
# 若是云服务器,还需在控制台安全组放行 18080
```

仅内网使用则不放行，用 SSH 隧道访问：`ssh -L 18080:127.0.0.1:18080 root@<服务器IP>`。

## 6. 验证

```bash
curl -s http://127.0.0.1:18080/healthz          # {"ok":true}（注意:healthz 在根路径,不带 /api/v1 前缀）
curl -s -o /dev/null -w "%{http_code}\n" http://127.0.0.1:18080/   # 200
```

浏览器打开 `http://<服务器IP>:18080`，用 admin + `.env` 里的密码登录，**立即在右上角头像→修改密码**。

## 7.（可选）挂到已有 nginx 的 80/443 + 域名

你服务器 80 已有服务（特征像 nginx）。在其配置目录新增 vhost：

```nginx
server {
    listen 80;
    server_name crm.example.com;          # 换成你的域名
    client_max_body_size 12m;             # 与后端上传限制一致

    location / {
        proxy_pass http://127.0.0.1:18080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
}
```

HTTPS 建议：certbot --nginx -d crm.example.com（证书自动续期）。
注意：compose 里 CORSMiddleware 的 `ALLOWED_ORIGINS` 默认放行同源（经 18080 直连），走 nginx 反代仍是同源，无需改动。

## 8. 演示账号（可选，R5 缺陷O）

线上默认只创建 admin。如需多角色演示/试用（销售/主管/交付视角），编辑 `.env` 加一行后重启：

```bash
echo "DEMO_ACCOUNTS=true" >> /www/wwwroot/CRM/deploy/.env
docker compose restart api   # 重启后自动补建（幂等）
```

账号：zhangwei / lina（销售）、chenjie（主管）、wangfang（交付运营），密码统一 `Demo!2026`，登录后请立即改密。
对外演示结束后建议 `DEMO_ACCOUNTS=false` 并重启、停用这些账号。

## 9. 日常运维

```bash
cd /opt/crm/deploy
docker compose logs -f api          # 看后端日志
bash backup.sh                      # 手动备份（MySQL 全量 + 卷信息 → deploy/backups/）
# 建议 crontab 每日备份：
# 0 3 * * * cd /opt/crm/deploy && bash backup.sh >> backups/backup.log 2>&1

# 升级版本：替换代码后
docker compose build api web && docker compose up -d
```

数据持久化：MySQL 在 `mysql_data` 卷中，`docker compose down` 不丢数据（`down -v` 才会删卷，勿用）。

## 安全提醒

- `.env` 权限收紧：`chmod 600 .env`
- 切勿把 18080 暴露到公网而不加 HTTPS；建议按第 7 步走域名 + TLS
- 管理员初始密码首次登录后立即修改；测试遗留账号（zhangwei/lina/wangfang/chenjie）上线前停用或改密

# 运维脚本

数据库是这套系统里唯一「丢了就重建不出来」的东西：文档分块、向量、摘要、会话记录、评价数据全在里面。
`campus_data/` 是知识库的源文件，换向量模型要重建索引时还得靠它，所以一并备份。

## 备份

```bash
./scripts/backup.sh              # 数据库 + 配置
WITH_DATA=1 ./scripts/backup.sh  # 额外打包 campus_data 源语料
```

产物（默认写到 `./backups/`）：

| 文件 | 内容 |
| --- | --- |
| `student_rag-<时间戳>.dump` | `pg_dump -Fc` 自定义格式，自带压缩，支持选择性恢复（约 700MB） |
| `assets-<时间戳>.tar.gz` | 默认只含 `.env`、`docker-compose.yml`、`database/`、技术手册 |

默认保留最近 **5 份**，可用环境变量调整：

```bash
BACKUP_DIR=/data/bak KEEP=20 ./scripts/backup.sh
```

**为什么 `campus_data` 默认不打进包**：它现在有 7.5 万个文件（含历史全量快照、附件），
打包接近 1GB、要跑几分钟，而其中真正不可再生的只有源语料本身。需要完整归档时加 `WITH_DATA=1`。

**注意磁盘占用**：数据库本身 2.5GB（`document_chunks` 的向量占 2GB），
单份 dump 约 700MB。保留 5 份约 3.5GB，跑之前确认磁盘余量。

脚本会校验备份文件头是否为 `PGDMP`：磁盘满或权限错时 `pg_dump` 可能留下一个空文件，
不校验的话要等到恢复那天才发现备份是废的。

## 恢复

```bash
./scripts/restore.sh backups/student_rag-20261118-220000.dump
```

恢复流程：

1. 校验文件格式；
2. **先自动做一次「恢复前快照」**（`backups/before-restore-*.dump`）；
3. 停止后端容器（避免恢复期间继续写库）；
4. `pg_restore --clean --if-exists --no-owner`；
5. 启动后端并轮询 `/api/health` 直到返回 200。

恢复会 DROP 现有对象，脚本默认要求输入 `yes` 二次确认。自动化场景可传 `FORCE=1`。

## 定时执行

Windows 任务计划程序（每天 2:00）：

```powershell
schtasks /create /tn "RAG-Backup" /tr "C:\Program Files\Git\bin\bash.exe -lc 'cd /e/毕业设计/RAG问答系统/Demo && ./scripts/backup.sh'" /sc daily /st 02:00
```

Linux / macOS cron：

```cron
0 2 * * * cd /path/to/Demo && ./scripts/backup.sh >> logs/backup.log 2>&1
```

## 恢复后要检查什么

```bash
# 数据量是否符合预期
docker exec rag-postgres psql -U postgres -d student_rag -c \
  "SELECT status, COUNT(*) FROM documents GROUP BY status ORDER BY status;"

# 向量是否还在（清空向量的文档答不了问题）
docker exec rag-postgres psql -U postgres -d student_rag -c \
  "SELECT COUNT(*) FROM document_chunks WHERE embedding IS NOT NULL;"

# 端到端
curl -s http://localhost:8080/api/health | head -c 300
```

如果 `embedding` 为空但文档还在，说明恢复的备份早于向量化，需要重新审核发布触发重建，
或调用 `POST /api/knowledge/reindex`。

## 账号与验证

### `reset-admin.sh` —— 重置管理员口令

生成 16 位随机强密码 → BCrypt 写库 → 清零失败计数与锁定 → **只在终端打印一次**。
口令不写在任何文档/脚本默认值里（五轮审计 P1）。

```bash
./scripts/reset-admin.sh            # 重置 admin
./scripts/reset-admin.sh someuser   # 重置指定用户
```

### `smoke-test.sh` —— 接口冒烟（9 项断言）

健康 / 登录 / 当前用户 / 文档列表（分页）/ 会话历史 / 统计 / 导航 / 反馈 / 一次真实问答。
口令必须显式传入，不再有默认值：

```bash
ADMIN_PWD='<reset-admin 打印的口令>' bash scripts/smoke-test.sh            # 接口
ADMIN_PWD='<口令>' bash scripts/smoke-test.sh --with-ask                  # 含真实问答
```

### `verify-empty-db.sh` —— 空库可重建验证

起一个独立容器（127.0.0.1:15432，不碰现有库），从 `docker-entrypoint-initdb.d`
完整初始化，断言 14 张表 + 10 个关键列。改过 init.sql / 迁移脚本后跑一次：

```bash
bash scripts/verify-empty-db.sh
```

### `setup-reader.sh` —— 创建只读账号

给评测/表格查询用的 `rag_reader` 账号，密码写入 `.env` 的 `RAG_READER_PASSWORD`。

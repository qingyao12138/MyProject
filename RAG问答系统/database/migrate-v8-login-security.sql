-- v8: 账号级登录失败锁定
--
-- 背景：现有 ApiRateLimitFilter 只按 IP 限流（登录 5 次/分）。换 IP 或
-- 分布式拨号即可绕过，挡不住针对同一账号的慢速爆破。这里补账号维度的
-- 失败计数：连续失败 5 次锁 15 分钟，成功登录清零。
--
-- 执行：
--   docker exec -i rag-postgres psql -U postgres -d student_rag < database/migrate-v8-login-security.sql
-- 或进入 psql 后 \i 执行。

ALTER TABLE users ADD COLUMN IF NOT EXISTS failed_attempts INT NOT NULL DEFAULT 0;
ALTER TABLE users ADD COLUMN IF NOT EXISTS locked_until TIMESTAMP;

COMMENT ON COLUMN users.failed_attempts IS '连续登录失败次数，成功登录后清零';
COMMENT ON COLUMN users.locked_until IS '锁定截止时间，NULL 表示未锁定';

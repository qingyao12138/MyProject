#!/usr/bin/env bash
#
# 重置管理员密码（生成随机强密码 → BCrypt → 写库 → 只在终端打印一次）
#
# 为什么需要它：
#   init.sql 里的 admin 哈希对应一个只有部署者才知道的密码，而"部署者"未必要看聊天记录。
#   换台机器部署、或交接给别人时，需要一条可重复执行的重置路径。
#
# 用法：
#   ./scripts/reset-admin.sh              # 重置 admin
#   ./scripts/reset-admin.sh someuser     # 重置指定用户
#
# 前置：rag-postgres 容器在运行；本机有带 bcrypt 的 Python（脚本自动探测）。
set -euo pipefail

export MSYS_NO_PATHCONV=1
export MSYS2_ARG_CONV_EXCL="*"

cd "$(dirname "$0")/.."

USERNAME=${1:-admin}
CONTAINER=${PG_CONTAINER:-rag-postgres}
DB=${PG_DB:-student_rag}
DB_USER=${PG_USER:-postgres}

if [ -f .env ]; then
  # shellcheck disable=SC1091
  set -a; . ./.env; set +a
fi

if ! docker ps --format '{{.Names}}' | grep -qx "$CONTAINER"; then
  echo "[FAIL] 容器 $CONTAINER 未运行，先 docker compose up -d postgres" >&2
  exit 1
fi

# 16 位随机密码：去掉 shell/URL 里的麻烦字符，仍保留大小写与数字
NEW_PWD=$(openssl rand -base64 24 | tr -dc 'A-Za-z0-9' | cut -c1-16)

# 依次尝试可用的 python 解释器（Windows 上常有 python / py -3.x 多个版本）
gen_hash() {
  local pwd="$1" py
  for py in "python3" "python" "py -3.14" "py -3"; do
    if $py -c "import bcrypt" >/dev/null 2>&1; then
      $py -c "import bcrypt,sys; print(bcrypt.hashpw(sys.argv[1].encode(), bcrypt.gensalt(10)).decode())" "$pwd"
      return 0
    fi
  done
  return 1
}

HASH=$(gen_hash "$NEW_PWD") || {
  echo "[FAIL] 找不到带 bcrypt 的 Python。装一个后重试：" >&2
  echo "       python -m pip install bcrypt" >&2
  echo "       或用任意 BCrypt 工具生成 hash 后手工执行 UPDATE。" >&2
  exit 1
}

# 注入防护：SQL 字面量里的单引号翻倍（' → ''），使其无法逃逸字符串。
# 五轮审计 P2-3 指出原实现直接拼 $1 可被单引号破坏。先试过 psql -v 绑定，
# 但 -v 的变量插值与 -c / docker exec 组合行为不可靠（两次实测报错），改用转义。
# BCrypt hash 的字符集是 [./A-Za-z0-9]，天然不含单引号，无需处理。
SAFE_USER=${USERNAME//\'/\'\'}

docker exec "$CONTAINER" psql -U "$DB_USER" -d "$DB" -v ON_ERROR_STOP=1 -q \
  -c "UPDATE users SET password = '${HASH}', failed_attempts = 0, locked_until = NULL
      WHERE username = '${SAFE_USER}';"

AFFECTED=$(docker exec "$CONTAINER" psql -U "$DB_USER" -d "$DB" -tAc \
  "SELECT count(*) FROM users WHERE username = '${SAFE_USER}';")

if [ "$AFFECTED" = "0" ]; then
  echo "[WARN] 用户 ${USERNAME} 不存在，什么也没改。" >&2
  exit 1
fi

cat <<MSG

============================================================
 用户 ${USERNAME} 的密码已重置（失败计数与锁定状态一并清零）
 新密码：${NEW_PWD}
============================================================
 这串密码只显示这一次，请立即登录并修改。
 若仍登录失败，检查 users.status（0=禁用）。
MSG

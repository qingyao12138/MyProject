#!/usr/bin/env bash
#
# 空库部署冒烟测试：证明确实"换台机器能跑"，而不是只有作者这台能跑。
#
# 用法：
#   ./scripts/smoke-test.sh                       # 用默认 admin 密码
#   ADMIN_PWD=xxx ./scripts/smoke-test.sh         # 指定密码
#   BASE=http://127.0.0.1:8080 ./scripts/smoke-test.sh
#
# 覆盖：健康 → 登录 → 当前用户 → 文档列表 → 会话历史 → 知识库统计
#       → 办事导航 → 反馈列表 → 一次问答（可选，加 --with-ask）
#
# 退出码：0 全部通过；1 有失败项
set -uo pipefail

export MSYS_NO_PATHCONV=1
export MSYS2_ARG_CONV_EXCL="*"

BASE=${BASE:-http://127.0.0.1:8080}
# 本机若有 HTTP_PROXY（Fiddler/Clash 等），curl 会把 127.0.0.1 也交给代理，
# 结果拿到的是代理的 502 "upstream connect failed"，看起来像后端挂了。本机地址一律绕过。
case "$BASE" in
  *127.0.0.1*|*localhost*) export NO_PROXY="*" no_proxy="*" ;;
esac
ADMIN_USER=${ADMIN_USER:-admin}
# 口令不再给默认值（五轮审计 P1）：123456 写进交付物等于把最高权限口令公开。
# 未设置 ADMIN_PWD 时直接报错退出——冒烟测试必须显式声明凭据来源。
if [ -z "${ADMIN_PWD:-}" ]; then
  echo "[FAIL] 未设置 ADMIN_PWD 环境变量。用法：ADMIN_PWD='你的密码' bash scripts/smoke-test.sh" >&2
  echo "       （admin 口令由 scripts/reset-admin.sh 生成，只打印一次）" >&2
  exit 1
fi
WITH_ASK=0
[ "${1:-}" = "--with-ask" ] && WITH_ASK=1

PASS=0; FAIL=0
ok()   { PASS=$((PASS+1)); printf '  [OK]   %s\n' "$1"; }
bad()  { FAIL=$((FAIL+1)); printf '  [FAIL] %s  %s\n' "$1" "${2:-}"; }

# 打一个接口，校验 HTTP 码与业务 code
# $1=名称 $2=方法 $3=路径 $4=预期码 $5=额外 curl 参数（可选） $6=超时秒数（可选，默认 30）
hit() {
  local name="$1" method="$2" path="$3" want="$4" extra="${5:-}" tmo="${6:-30}"
  local resp code body
  resp=$(eval curl -s -o /tmp/smoke_body.$$ -w '%{http_code}' -X "$method" \
         ${extra:+"$extra"} "$BASE$path" --max-time "$tmo" 2>/dev/null)
  code="$resp"
  body=$(cat /tmp/smoke_body.$$ 2>/dev/null)
  rm -f /tmp/smoke_body.$$
  if [ "$code" != "$want" ]; then
    # 000 是 curl 自己给的码：连接失败或超过 --max-time，和业务无关
    if [ "$code" = "000" ]; then
      bad "$name" "HTTP 000（${tmo}s 内没有响应：服务没起，或模型冷加载慢。预热后再跑）"
      return 1
    fi
    bad "$name" "HTTP $code（期望 $want）${body:+ | ${body:0:120}}"
    return 1
  fi
  ok "$name (HTTP $code)"
}

echo "目标：$BASE"
echo

echo "[1/8] 健康检查"
hit "GET /api/health" GET /api/health 200

echo "[2/8] 登录"
LOGIN_BODY=$(curl -s -X POST "$BASE/api/auth/login" \
  -H 'Content-Type: application/json' \
  -d "{\"username\":\"$ADMIN_USER\",\"password\":\"$ADMIN_PWD\"}" --max-time 30 2>/dev/null)
TOKEN=$(printf '%s' "$LOGIN_BODY" | sed -n 's/.*"token"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p')
if [ -n "$TOKEN" ]; then
  ok "POST /api/auth/login 拿到 token"
else
  bad "POST /api/auth/login" "没有 token，先跑 ./scripts/reset-admin.sh | 响应：${LOGIN_BODY:0:160}"
  echo
  echo "登录失败，后续需要鉴权的用例无法继续。"
  exit 1
fi
AUTH="Authorization: Bearer $TOKEN"

echo "[3/8] 当前用户"
hit "GET /api/user/info" GET /api/user/info 200 "-H '$AUTH'"

echo "[4/8] 文档列表（空库应为空数组而不是 500）"
hit "GET /api/knowledge/documents" GET "/api/knowledge/documents?page=1&size=5" 200 "-H '$AUTH'"

echo "[5/8] 会话历史（验证 chat_history.session_title 列存在）"
hit "GET /api/chat/history" GET "/api/chat/history?page=1&size=5" 200 "-H '$AUTH'"

echo "[6/8] 数据统计 / 办事导航"
hit "GET /api/statistics" GET /api/statistics 200 "-H '$AUTH'"
hit "GET /api/navigation/list" GET /api/navigation/list 200 "-H '$AUTH'"

echo "[7/8] 反馈列表（验证 answer_feedback 表存在）"
hit "GET /api/feedback/list" GET /api/feedback/list 200 "-H '$AUTH'"

echo "[8/8] 一次问答"
if [ "$WITH_ASK" = "1" ]; then
  # 给 180s：重启后第一次问答要加载 9B 模型 + 建连，实测 31s，30s 会误判成失败
  hit "POST /api/chat/ask" POST /api/chat/ask 200 \
      "-H '$AUTH' -H 'Content-Type: application/json' -d '{\"question\":\"图书馆开放时间\",\"thinkLevel\":\"off\"}'" 180
else
  echo "  [SKIP] 跳过（会加载模型，加 --with-ask 启用）"
fi

echo
echo "============================================"
printf ' 通过 %d 项，失败 %d 项\n' "$PASS" "$FAIL"
echo "============================================"
[ "$FAIL" -eq 0 ] || exit 1

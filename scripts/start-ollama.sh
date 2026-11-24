#!/usr/bin/env bash
#
# 启动宿主机 Ollama（容器通过 host.docker.internal:11434 访问它）
#
# 为什么需要这个脚本：
#   Ollama 不是容器，是宿主机上的独立进程。它会随终端/会话退出而消失，
#   表现是 /api/health 返回 503、components 里 ollama-embedding / ollama-chat 两个 DOWN，
#   而数据库、rerank、ocr 全是 UP——看起来像"模型坏了"，其实只是进程没了。
#
# 两个必须显式指定的环境变量：
#   OLLAMA_MODELS  模型不在默认目录（本项目用 ollama_data/models），
#                  不指就会 /api/tags 为空，检索侧静默 400。
#                  注意是 models 子目录：里面有 manifests/（旧版）和 manifests-v2/（新版）。
#   OLLAMA_HOST    必须是 0.0.0.0:11434。容器经 host.docker.internal 访问，
#                  只听 127.0.0.1 的话容器连不上（容器到宿主机走 vEthernet，
#                  不是回环）。安全边界靠防火墙而不是绑回环：
#                  先跑一次 ./scripts/harden-ollama.ps1（管理员），
#                  阻断 Wi-Fi/公用网络上的 11434 入站，容器链路不受影响。
#                  这是测评报告 SEC-06 的整改方式——报告建议的"绑 127.0.0.1"
#                  在容器化部署下会直接把问答打断，不能照抄。
#
# 用法：
#   ./scripts/start-ollama.sh          # 前台运行，Ctrl+C 停止
#   nohup ./scripts/start-ollama.sh &  # 后台常驻（不推荐，容易忘记）
use_win_path() {
  if command -v cygpath >/dev/null 2>&1; then
    cygpath -w "$1"
  else
    printf '%s' "$1"
  fi
}

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
MODELS="$(use_win_path "$ROOT/ollama_data/models")"

if [ ! -d "$ROOT/ollama_data/models/manifests" ] && [ ! -d "$ROOT/ollama_data/models/manifests-v2" ]; then
  echo "[FAIL] 模型目录不存在：$MODELS" >&2
  echo "       期望包含 manifests/ 或 manifests-v2/" >&2
  exit 1
fi

OLLAMA_BIN=${OLLAMA_BIN:-ollama}
if ! command -v "$OLLAMA_BIN" >/dev/null 2>&1; then
  # Windows 默认安装位置
  for candidate in \
    "$LOCALAPPDATA/Programs/Ollama/ollama.exe" \
    "/c/Users/$USER/AppData/Local/Programs/Ollama/ollama.exe"; do
    if [ -x "$candidate" ]; then
      OLLAMA_BIN="$candidate"
      break
    fi
  done
fi

if ! command -v "$OLLAMA_BIN" >/dev/null 2>&1 && [ ! -x "$OLLAMA_BIN" ]; then
  echo "[FAIL] 找不到 ollama 可执行文件，可设置 OLLAMA_BIN 指定路径" >&2
  exit 1
fi

echo "模型目录：$MODELS"
echo "监听地址：0.0.0.0:11434"
echo "启动后可用 curl http://localhost:11434/api/tags 确认模型已加载"
echo

OLLAMA_MODELS="$MODELS" OLLAMA_HOST=0.0.0.0:11434 "$OLLAMA_BIN" serve

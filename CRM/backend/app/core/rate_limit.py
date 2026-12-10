"""登录防爆破（P5 安全审计）：进程内滑动窗口，**只计失败**。

单团队单进程部署足够；多实例时换共享存储（替换 _hits 即可）。
"""

import threading
import time

from app.core.errors import RateLimitError

_lock = threading.Lock()
_failures: dict[str, list[float]] = {}


def ensure_not_blocked(key: str, limit: int, window_seconds: int) -> None:
    """窗口内失败次数超限则拒绝本次尝试。"""
    now = time.monotonic()
    with _lock:
        hits = [t for t in _failures.get(key, []) if now - t < window_seconds]
        _failures[key] = hits
        if len(hits) >= limit:
            retry_after = int(window_seconds - (now - hits[0])) + 1  # 黑盒 BUG-19：告知剩余时间
            raise RateLimitError(f"尝试过于频繁，请 {retry_after} 秒后再试")


def record_failure(key: str, window_seconds: int) -> None:
    """记录一次失败尝试。"""
    now = time.monotonic()
    with _lock:
        hits = [t for t in _failures.get(key, []) if now - t < window_seconds]
        hits.append(now)
        _failures[key] = hits


def reset(key: str | None = None) -> None:
    """测试用：清空计数。"""
    with _lock:
        if key is None:
            _failures.clear()
        else:
            _failures.pop(key, None)

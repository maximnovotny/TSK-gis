"""Small in-process sliding-window rate limiter.

Good enough for a single API instance. When the API is scaled horizontally,
swap `RateLimiter` for a Redis-backed implementation with the same interface.
"""

from __future__ import annotations

import threading
import time
from collections import defaultdict, deque

from fastapi import HTTPException, Request, status

from app.core.config import get_settings
from app.core.security import client_ip


def parse_rule(rule: str) -> tuple[int, int]:
    count, seconds = rule.split("/")
    return int(count), int(seconds)


class RateLimiter:
    def __init__(self) -> None:
        self._hits: dict[str, deque[float]] = defaultdict(deque)
        self._lock = threading.Lock()

    def hit(self, key: str, limit: int, window: int) -> bool:
        now = time.monotonic()
        with self._lock:
            q = self._hits[key]
            while q and q[0] <= now - window:
                q.popleft()
            if len(q) >= limit:
                return False
            q.append(now)
            return True

    def reset(self) -> None:
        with self._lock:
            self._hits.clear()


limiter = RateLimiter()


def rate_limit(scope: str, *setting_names: str):
    """FastAPI dependency enforcing one or more rules from settings."""

    def dependency(request: Request) -> None:
        settings = get_settings()
        ip = client_ip(request)
        for name in setting_names:
            limit, window = parse_rule(getattr(settings, name))
            if not limiter.hit(f"{scope}:{name}:{ip}", limit, window):
                raise HTTPException(
                    status_code=status.HTTP_429_TOO_MANY_REQUESTS,
                    detail="Příliš mnoho požadavků. Zkus to prosím za chvíli znovu.",
                )

    return dependency

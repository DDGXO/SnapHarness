"""Menunggu kondisi layar, bukan tidur tetap."""
from __future__ import annotations

import time
from typing import Callable

from .model import Snapshot
from .query import matches_text

Provider = Callable[[], Snapshot]


def condition_met(snapshot: Snapshot, wait: dict) -> bool:
    if "text" in wait:
        if not any(matches_text(e, str(wait["text"])) for e in snapshot.elements):
            return False
    if "package" in wait and snapshot.package != wait["package"]:
        return False
    if "screen" in wait and wait["screen"] not in {
        snapshot.package,
        snapshot.window,
    }:
        return False
    if "ref" in wait and snapshot.find(str(wait["ref"])) is None:
        return False
    if "gone" in wait:
        gone = str(wait["gone"])
        if snapshot.find(gone) is not None:
            return False
        if any(matches_text(e, gone) for e in snapshot.elements):
            return False
    for key in ("keyboard", "orientation", "screen", "lock"):
        if key in wait and str((snapshot.state or {}).get(key, "unknown")) != str(wait[key]):
            return False
    return True


def wait_until(
    provider: Provider,
    wait: dict,
    timeout_s: float = 5.0,
    interval_s: float = 0.05,
    clock: Callable[[], float] = time.monotonic,
    sleep: Callable[[float], None] = time.sleep,
) -> tuple[Snapshot, bool]:
    """Poll sampai kondisi tercapai; kembalikan snapshot terakhir.

    Boolean kedua False berarti deadline lewat tanpa kondisi
    tercapai, pemanggil wajib melaporkannya sebagai timeout.
    """
    deadline = clock() + timeout_s
    while True:
        snapshot = provider()
        if condition_met(snapshot, wait):
            return snapshot, True
        if clock() >= deadline:
            return snapshot, False
        sleep(min(interval_s, max(0.0, deadline - clock())))


def wait_for(
    provider: Provider,
    wait: dict,
    timeout_s: float = 5.0,
    interval_s: float = 0.05,
    clock: Callable[[], float] = time.monotonic,
    sleep: Callable[[float], None] = time.sleep,
) -> Snapshot | None:
    snapshot, met = wait_until(provider, wait, timeout_s, interval_s, clock, sleep)
    return snapshot if met else None

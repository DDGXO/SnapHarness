"""Makro deterministik: cari lalu tekan, scroll sampai target."""
from __future__ import annotations

from .executor import Executor
from .model import Snapshot
from .query import best_unique, matches_text, query_matches
from .waiter import Provider


class AmbiguousMatch(Exception):
    def __init__(self, text: str, snapshot: Snapshot, refs: list[str]):
        super().__init__(f"teks ambigu: {text!r} cocok {refs}")
        self.snapshot = snapshot
        self.refs = refs


class MacroNotFound(LookupError):
    """LookupError yang membawa snapshot terakhir untuk respons error."""

    def __init__(self, message: str, snapshot: Snapshot, code: str = "not_found"):
        super().__init__(message)
        self.snapshot = snapshot
        self.code = code


def find_and_tap(
    provider: Provider, executor: Executor, text: str, query: dict | None = None
) -> Snapshot:
    snapshot = provider()
    criteria = dict(query or {})
    criteria.update({"text": text, "clickable": True})
    matches = query_matches(snapshot.elements, criteria)
    if not matches:
        raise MacroNotFound(f"teks tidak ditemukan: {text!r}", snapshot)
    target = best_unique(matches)
    if target is None:
        raise AmbiguousMatch(
            text, snapshot, [element.ref for _, element in matches]
        )
    result = executor.tap(target)
    if result is False:
        raise MacroNotFound("tap gagal", snapshot, code="action_failed")
    return provider()


def scroll_until(
    provider: Provider,
    executor: Executor,
    text: str,
    max_scrolls: int = 20,
    direction: str = "down",
) -> Snapshot:
    snapshot = provider()
    for _ in range(max_scrolls + 1):
        if any(matches_text(e, text) for e in snapshot.elements):
            return snapshot
        scrollable = next(
            (e for e in snapshot.elements if e.node.scrollable), None
        )
        if scrollable is None:
            raise MacroNotFound("tidak ada elemen scrollable", snapshot)
        if executor.scroll(scrollable, direction) is False:
            raise MacroNotFound("scroll gagal", snapshot, code="action_failed")
        snapshot = provider()
    raise MacroNotFound(
        f"target tidak muncul sesudah {max_scrolls} scroll: {text!r}", snapshot
    )

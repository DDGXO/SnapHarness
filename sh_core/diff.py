"""Diff ringkas antar-snapshot berdasarkan sidik jari elemen."""
from __future__ import annotations

from dataclasses import dataclass

from .fingerprint import core_key
from .model import Element, Snapshot
from .snapshot import quote_text


@dataclass(frozen=True)
class SnapshotDiff:
    added: tuple[Element, ...]
    removed: tuple[Element, ...]
    changed: tuple[Element, ...]

    @property
    def empty(self) -> bool:
        return not (self.added or self.removed or self.changed)

    def render(self) -> str:
        lines = []
        lines += [f'+ {e.ref} "{quote_text(e.label)}"' for e in self.added]
        lines += [f'- {e.ref} "{quote_text(e.label)}"' for e in self.removed]
        lines += [f'~ {e.ref} "{quote_text(e.label)}"' for e in self.changed]
        return "\n".join(lines) if lines else "(tidak berubah)"


def _state(element: Element) -> tuple:
    node = element.node
    return (node.focused, node.enabled, node.checked, node.selected, node.bounds)


def diff(old: Snapshot, new: Snapshot) -> SnapshotDiff:
    old_by_key = {core_key(e): e for e in old.elements}
    new_by_key = {core_key(e): e for e in new.elements}
    added = tuple(e for k, e in new_by_key.items() if k not in old_by_key)
    removed = tuple(e for k, e in old_by_key.items() if k not in new_by_key)
    changed = tuple(
        e
        for k, e in new_by_key.items()
        if k in old_by_key and _state(e) != _state(old_by_key[k])
    )
    return SnapshotDiff(added=added, removed=removed, changed=changed)

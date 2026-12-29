"""Data model murni: node UI mentah dan elemen snapshot.

Tidak ada dependensi Android di sini. Daemon Android memetakan
AccessibilityNodeInfo menjadi Node, logika host mengolahnya.
"""
from __future__ import annotations

from dataclasses import dataclass, field

Bounds = tuple[int, int, int, int]  # left, top, right, bottom


@dataclass(frozen=True)
class Node:
    package: str = ""
    window_id: int = 0
    window_type: str = "application"
    resource_id: str = ""
    class_name: str = ""
    role: str = ""
    text: str = ""
    content_desc: str = ""
    hint: str = ""
    bounds: Bounds = (0, 0, 0, 0)
    visible: bool = True
    enabled: bool = True
    clickable: bool = False
    long_clickable: bool = False
    editable: bool = False
    password: bool = False
    scrollable: bool = False
    focused: bool = False
    checked: bool | None = None
    selected: bool = False
    actions: frozenset[str] = frozenset()
    children: tuple["Node", ...] = ()

    @property
    def label(self) -> str:
        return (self.text or self.content_desc or "").strip()

    @property
    def interactive(self) -> bool:
        return self.clickable or self.editable or self.scrollable or bool(self.actions)


@dataclass(frozen=True)
class Element:
    """Satu baris snapshot: node yang lolos pemangkasan."""

    node: Node
    parent_path: tuple[str, ...] = ()
    subtitle: str = ""
    parent_ref: str = ""
    internal_id: str = ""
    alias: str = ""
    parent_index: int = -1

    @property
    def ref(self) -> str:
        return "@" + (self.alias or self.internal_id)

    @property
    def label(self) -> str:
        return self.node.label

    def with_refs(self, internal_id: str, alias: str, parent_ref: str = "") -> "Element":
        return Element(
            node=self.node,
            parent_path=self.parent_path,
            subtitle=self.subtitle,
            parent_ref=parent_ref or self.parent_ref,
            internal_id=internal_id,
            alias=alias,
            parent_index=self.parent_index,
        )

    def with_parent_ref(self, parent_ref: str) -> "Element":
        return Element(
            node=self.node,
            parent_path=self.parent_path,
            subtitle=self.subtitle,
            parent_ref=parent_ref,
            internal_id=self.internal_id,
            alias=self.alias,
            parent_index=self.parent_index,
        )


@dataclass(frozen=True)
class Snapshot:
    package: str
    generation: int
    elements: tuple[Element, ...] = field(default_factory=tuple)
    window: str = ""
    session: str = ""
    state: dict = field(default_factory=dict)

    def find(self, ref: str) -> Element | None:
        wanted = ref if ref.startswith("@") else "@" + ref
        for element in self.elements:
            if element.ref == wanted or "@" + element.internal_id == wanted:
                return element
        return None

    def find_text(self, text: str) -> Element | None:
        target = " ".join(text.split()).casefold()
        for element in self.elements:
            if " ".join(element.label.split()).casefold() == target:
                return element
            first = element.subtitle.split(" · ", 1)[0].split("\n", 1)[0]
            if " ".join(first.split()).casefold() == target:
                return element
        return None

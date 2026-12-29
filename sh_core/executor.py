"""Abstraksi executor: aksi semantik tanpa koordinat dari agent."""
from __future__ import annotations

from typing import Callable, Protocol

from .model import Element


class ActionError(Exception):
    """Aksi gagal dengan kode error protokol tertentu."""

    def __init__(self, code: str, message: str):
        super().__init__(message)
        self.code = code
        self.message = message


def tap_with_verification(
    element: Element,
    semantic_tap: Callable[[Element], bool],
    gesture_tap: Callable[[Element], bool],
    signature: Callable[[], object],
    relevant_change: Callable[[object, object], bool] | None = None,
) -> str:
    """Tap semantik dulu; gesture hanya bila terbukti tidak berubah.

    Mengembalikan "semantic", "gesture", atau "failed". Aksi semantik
    yang mengembalikan sukses tetapi tidak mengubah signature layar
    dianggap sukses palsu dan dicoba ulang sebagai gesture pada bounds
    elemen yang sama. Signature disediakan pemanggil supaya logika ini
    tetap murni dan bisa dites di host; daemon Android mencerminkannya.
    """
    before = signature()
    if semantic_tap(element):
        after = signature()
        # Perubahan ringan (bounds/fokus/daftar bergeser) bukan bukti
        # tap mencapai tujuannya; pemanggil bisa menuntut perubahan
        # yang relevan, misalnya field pencarian benar-benar terbuka.
        changed = relevant_change(before, after) if relevant_change else after != before
        if changed:
            return "semantic"
    return "gesture" if gesture_tap(element) else "failed"


class Executor(Protocol):
    def tap(self, element: Element) -> bool | None: ...
    def longpress(self, element: Element) -> bool | None: ...
    def fill(
        self, element: Element, text: str, submit: bool = False
    ) -> bool | None: ...
    def scroll(self, element: Element, direction: str) -> bool | None: ...
    def swipe(
        self, element: Element | None, direction: str
    ) -> bool | None: ...
    def back(self) -> bool | None: ...
    def home(self) -> bool | None: ...
    def system(self, action: str) -> bool | None: ...
    def open_app(self, target: str) -> bool | None: ...
    def open_search(self, target: str, text: str) -> bool | None: ...
    def open_url(
        self, url: str, target: str = ""
    ) -> bool | None: ...


class RecordingExecutor:
    """Executor untuk tes dan mode demo: mencatat, tidak menyentuh layar."""

    def __init__(self) -> None:
        self.calls: list[tuple] = []

    def tap(self, element: Element) -> None:
        self.calls.append(("tap", element.ref, element.label))

    def longpress(self, element: Element) -> None:
        self.calls.append(("longpress", element.ref, element.label))

    def fill(self, element: Element, text: str, submit: bool = False) -> None:
        self.calls.append(("fill", element.ref, text, submit))

    def scroll(self, element: Element, direction: str) -> None:
        self.calls.append(("scroll", element.ref, direction))

    def swipe(self, element: Element | None, direction: str) -> None:
        self.calls.append(
            ("swipe", element.ref if element is not None else "", direction)
        )

    def back(self) -> None:
        self.calls.append(("back",))

    def home(self) -> None:
        self.calls.append(("home",))

    def system(self, action: str) -> None:
        self.calls.append(("system", action))

    def open_app(self, target: str) -> None:
        self.calls.append(("open_app", target))

    def open_search(self, target: str, text: str) -> None:
        self.calls.append(("open_search", target, text))

    def open_url(self, url: str, target: str = "") -> None:
        self.calls.append(("open_url", url, target))

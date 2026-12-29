"""Ref-store: generasi snapshot, resolusi ref, dan penolakan ref basi."""
from __future__ import annotations

from dataclasses import dataclass

from .fingerprint import bounds_close, center_distance, core_key
from .model import Element, Node, Snapshot
from .snapshot import build_snapshot


class StaleRef(Exception):
    """Ref tidak lagi menunjuk elemen yang sama secara unik."""

    def __init__(self, ref: str, reason: str, fresh: Snapshot):
        super().__init__(f"stale_ref {ref}: {reason}")
        self.ref = ref
        self.reason = reason
        self.fresh = fresh


@dataclass(frozen=True)
class Resolved:
    element: Element
    remapped: bool


class RefStore:
    """Menyimpan snapshot terakhir dan memvalidasi ref sebelum aksi."""

    def __init__(self, session: str = "") -> None:
        self.generation = 0
        self.current: Snapshot | None = None
        self.session = session

    def capture(self, root: Node, window: str = "") -> Snapshot:
        self.generation += 1
        self.current = build_snapshot(
            root, self.generation, window, session=self.session
        )
        return self.current

    def resolve(self, ref: str, fresh_root: Node, window: str = "") -> Resolved:
        """Validasi ref terhadap tree terbaru.

        Tree terbaru selalu diambil sebelum aksi. Bila elemen yang sama
        ditemukan unik, ref dipetakan ulang. Bila hilang atau ambigu,
        StaleRef membawa snapshot segar untuk respons yang sama.
        """
        if self.current is None:
            fresh = self.capture(fresh_root, window)
            raise StaleRef(ref, "belum ada snapshot", fresh)
        wanted = self.current.find(ref)
        fresh = self.capture(fresh_root, window)
        if wanted is None:
            raise StaleRef(ref, "ref tidak dikenal", fresh)
        candidates = [
            element
            for element in fresh.elements
            if core_key(element) == core_key(wanted)
            and bounds_close(wanted.node.bounds, element.node.bounds)
        ]
        if not candidates:
            raise StaleRef(ref, "elemen hilang atau berubah", fresh)
        # Elemen identik berderet (mis. tombol "Mengobrol" tiap saran
        # kontak) tetap bisa dipetakan bila satu kandidat jelas paling
        # dekat dengan bounds asal. Ambigu hanya bila jaraknya seri.
        candidates.sort(
            key=lambda element: center_distance(
                wanted.node.bounds, element.node.bounds
            )
        )
        if len(candidates) > 1:
            nearest = center_distance(
                wanted.node.bounds, candidates[0].node.bounds
            )
            second = center_distance(
                wanted.node.bounds, candidates[1].node.bounds
            )
            if second - nearest <= 24:
                raise StaleRef(ref, "kandidat ambigu", fresh)
        found = candidates[0]
        return Resolved(element=found, remapped=found.ref != wanted.ref)

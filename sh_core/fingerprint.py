"""Sidik jari elemen untuk deteksi ref basi dan pemetaan ulang."""
from __future__ import annotations

import unicodedata

from .model import Bounds, Element


def normalize(value: str) -> str:
    value = unicodedata.normalize("NFKC", value or "")
    value = "".join(ch for ch in value if ch not in "​‌‍﻿")
    return " ".join(value.split()).casefold()


def core_key(element: Element) -> tuple:
    """Identitas elemen tanpa bounds dan generasi.

    Bounds sengaja dikeluarkan: daftar boleh bergeser sedikit tanpa
    membuat ref langsung basi. Pergeseran dinilai terpisah.
    """
    node = element.node
    return (
        node.package,
        node.window_id,
        normalize(node.resource_id),
        normalize(node.role or node.class_name),
        normalize(node.text),
        normalize(node.content_desc),
        normalize(element.subtitle),
        tuple(normalize(part) for part in element.parent_path),
    )


def center(bounds: Bounds) -> tuple[float, float]:
    left, top, right, bottom = bounds
    return ((left + right) / 2, (top + bottom) / 2)


def center_distance(old: Bounds, new: Bounds) -> float:
    ox, oy = center(old)
    nx, ny = center(new)
    return ((nx - ox) ** 2 + (ny - oy) ** 2) ** 0.5


def bounds_close(old: Bounds, new: Bounds) -> bool:
    """True bila elemen masih di tempat yang masuk akal sama."""
    if old == new:
        return True
    height = max(1, old[3] - old[1], new[3] - new[1])
    width = max(1, old[2] - old[0], new[2] - new[0])
    ox, oy = center(old)
    nx, ny = center(new)
    return abs(nx - ox) <= max(80, width) and abs(ny - oy) <= max(80, height * 2)

"""Pencarian elemen universal tanpa bergantung alias khusus aplikasi."""
from __future__ import annotations

import re

from .fingerprint import normalize
from .model import Element


def _segments(element: Element) -> list[str]:
    values = [element.label, element.node.hint]
    values.extend(re.split(r"\n| · ", element.subtitle or ""))
    values.extend(element.parent_path)
    return [normalize(value) for value in values if normalize(value)]


def _resource_leaf(element: Element) -> str:
    return normalize(
        element.node.resource_id.rsplit("/", 1)[-1].rsplit(":", 1)[-1]
    )


def text_score(element: Element, text: str, exact: bool = False) -> int:
    """Skor kecocokan teks; 0 berarti tidak cocok.

    Judul pada segmen subtitle gabungan tetap ditemukan, misalnya
    "Wi-Fi · Terhubung" cocok persis untuk query "Wi-Fi". Query
    multi-token boleh tersebar di label/subtitle/parent.
    """
    wanted = normalize(text)
    if not wanted:
        return 0
    segments = _segments(element)
    if wanted in segments:
        return 100
    if exact:
        return 0
    leaf = _resource_leaf(element)
    if wanted == leaf or wanted == leaf.replace("_", " "):
        return 95
    if any(wanted in segment for segment in segments):
        return 80
    combined = " ".join(segments + [leaf.replace("_", " ")])
    tokens = [token for token in re.split(r"[^a-z0-9]+", wanted) if token]
    if tokens and all(token in combined for token in tokens):
        return 60
    return 0


def matches_text(element: Element, text: str) -> bool:
    return text_score(element, text) > 0


def element_actions(element: Element) -> set[str]:
    node = element.node
    actions = set(node.actions)
    if node.clickable:
        actions.add("tap")
        actions.add("click")
    if node.long_clickable:
        actions.add("longpress")
    if node.editable:
        actions.add("fill")
    if node.scrollable:
        actions.add("scroll")
        actions.add("swipe")
    return actions


def query_matches(elements, query: dict) -> list[tuple[int, Element]]:
    """Filter dan urutkan elemen menurut query protokol.

    Kriteria yang didukung: text, exact, role, resource, action,
    package, clickable. Tanpa text, semua elemen yang lolos filter
    diberi skor dasar yang sama.
    """
    text = str(query.get("text") or "")
    exact = bool(query.get("exact"))
    role = normalize(str(query.get("role") or ""))
    resource = normalize(str(query.get("resource") or ""))
    action = normalize(str(query.get("action") or ""))
    package = normalize(str(query.get("package") or ""))
    clickable = query.get("clickable")
    found: list[tuple[int, Element]] = []
    for element in elements:
        node = element.node
        if role and normalize(node.role) != role:
            continue
        if package and normalize(node.package) != package:
            continue
        if resource:
            leaf = _resource_leaf(element)
            full = normalize(node.resource_id)
            if resource not in {leaf, full} and resource not in leaf:
                continue
        if action and action not in element_actions(element):
            continue
        if isinstance(clickable, bool) and node.clickable != clickable:
            continue
        score = text_score(element, text, exact=exact) if text else 50
        if score:
            # Elemen interaktif lebih berguna sebagai target aksi.
            if node.clickable or node.editable or node.scrollable:
                score += 5
            found.append((score, element))
    found.sort(key=lambda item: (-item[0], item[1].ref))
    return found


def best_unique(matches: list[tuple[int, Element]]):
    """Elemen skor tertinggi bila unik; None bila kosong/seri."""
    if not matches:
        return None
    if len(matches) > 1 and matches[0][0] == matches[1][0]:
        return None
    return matches[0][1]

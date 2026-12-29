"""Gerbang konfirmasi aksi berdampak; cermin ConfirmationGate.java."""
from __future__ import annotations

import re

from .fingerprint import normalize
from .model import Element

# Token konfirmasi yang sah adalah nama aksi terdeteksi, misalnya
# {"cmd":"tap","ref":"@install-x","confirm":"install"}.
ACTIONS = {
    "install": {"instal", "install", "pasang", "dapatkan", "get"},
    "update": {"update", "perbarui", "upgrade", "tingkatkan"},
    "delete": {
        "hapus", "delete", "remove", "buang", "uninstall", "copot",
        "hapus data", "clear data",
    },
    "send": {"kirim", "send", "kirim pesan", "send message"},
    "call": {
        "panggil", "call", "telepon", "phone call", "panggilan suara",
        "voice call", "panggilan video", "video call",
    },
    "pay": {
        "bayar", "pay", "beli", "buy", "checkout", "berlangganan",
        "subscribe", "purchase",
    },
    "grant": {
        "izinkan", "allow", "beri izin", "grant", "setujui izin",
        "allow permission",
    },
}

RESOURCE_HINTS = {
    "install": ("install", "get_button", "buy_button"),
    "update": ("update", "upgrade"),
    "delete": ("delete", "remove", "uninstall", "clear_data"),
    "send": ("send", "send_button", "btn_send"),
    "call": ("call", "dial", "voice_call", "video_call", "fab_call"),
    "pay": ("pay", "buy", "checkout", "subscribe", "purchase"),
    "grant": ("allow", "grant", "permission_allow"),
}


def _leaf(element: Element) -> str:
    return normalize(
        element.node.resource_id.rsplit("/", 1)[-1].rsplit(":", 1)[-1]
    )


def detected_action(element: Element) -> str:
    """Nama aksi berdampak yang jelas, atau string kosong.

    Baris judul yang kebetulan memuat kata seperti "Send" tidak
    digerbang. Label aksi persis pada view/text/row tetap digerbang:
    Play Store menaruh "Instal" di view/text non-klikabel di dalam
    row klikabel, dan tap ref itu bisa diteruskan executor ke
    wadah klikabelnya.
    """
    node = element.node
    label = normalize(element.label)
    title = normalize(
        element.label or re.split(r"\n| · ", element.subtitle or "")[0]
    )
    alias = normalize(element.alias)
    leaf = _leaf(element)
    for action, words in ACTIONS.items():
        if alias == action or alias.startswith(action + "-"):
            return action
        if node.role in {"button", "image", "tab"} and (
            label in words or title in words
        ):
            return action
        if node.role in {"view", "text", "row"} and label in words:
            return action
        if not node.clickable and not node.long_clickable:
            continue
        if any(hint == leaf or hint in leaf.split("_") for hint in RESOURCE_HINTS[action]):
            # Resource generik seperti "call" pada tab navigasi bukan
            # perintah menelepon; tab hanya digerbang oleh label/alias.
            if node.role != "tab":
                return action
    return ""


def confirmed(request: dict, action: str) -> bool:
    value = request.get("confirm")
    return isinstance(value, str) and normalize(value) == action

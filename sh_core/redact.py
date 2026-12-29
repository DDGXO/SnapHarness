"""Mode snapshot teredaksi: struktur tetap, teks pribadi disamarkan."""
from __future__ import annotations

import re

from .fingerprint import normalize
from .model import Element

SAFE_LABELS = {
    "cari", "search", "telusuri", "find", "kirim", "send", "instal",
    "install", "pasang", "update", "perbarui", "buka", "open", "tutup",
    "close", "kembali", "back", "berikutnya", "next", "sebelumnya",
    "previous", "selesai", "done", "batal", "cancel", "simpan", "save",
    "hapus", "delete", "tambah", "add", "baru", "new", "menu", "lainnya",
    "more", "pengaturan", "settings", "beranda", "home", "foto", "photo",
    "video", "album", "file", "files", "dokumen", "documents", "unduhan",
    "downloads", "kontak", "contacts", "panggilan", "calls", "pesan",
    "messages", "kamera", "camera", "galeri", "gallery", "terbaru",
    "recent", "semua", "all", "favorit", "favorite", "putar", "play",
    "jeda", "pause", "rekam", "record", "izinkan", "allow", "tolak",
    "deny", "setuju", "agree", "ok", "ya", "tidak", "yes", "no",
}


def safe_text(value: str) -> str:
    text = (value or "").strip()
    if not text:
        return ""
    words = [word for word in re.split(r"[^a-z0-9]+", normalize(text)) if word]
    if words and all(word in SAFE_LABELS or word.isdigit() for word in words):
        return text
    return "[redacted]"


def display_ref(element: Element, redacted: bool) -> str:
    """Ref tampil; mode teredaksi memakai id generik agar slug alias
    yang berasal dari nama pribadi tidak bocor. Id generik tetap sah
    untuk aksi karena registry mengenal internal_id."""
    if redacted:
        return "@" + element.internal_id
    return element.ref

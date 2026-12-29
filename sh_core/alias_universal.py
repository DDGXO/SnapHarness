"""Alias universal lintas aplikasi; cermin AliasUniversal.java."""
from __future__ import annotations

import re
import unicodedata

from .fingerprint import normalize
from .model import Element


def _slugify(value: str, limit: int = 40) -> str:
    value = unicodedata.normalize("NFKD", value or "")
    value = value.encode("ascii", "ignore").decode("ascii").lower()
    value = re.sub(r"[^a-z0-9]+", "-", value).strip("-")
    return value[:limit].strip("-") or "item"


def _resource_leaf(resource_id: str) -> str:
    return normalize(resource_id.rsplit("/", 1)[-1].rsplit(":", 1)[-1])


def _title(element: Element) -> str:
    return element.label or re.split(r"\n| · ", element.subtitle, maxsplit=1)[0]


# Alias aksi universal dari label persis (Indonesia/Inggris).
ACTION_LABELS = {
    "kembali": "back", "back": "back", "navigasi ke atas": "back",
    "navigate up": "back", "tutup": "close", "close": "close",
    "batal": "cancel", "cancel": "cancel", "simpan": "save",
    "save": "save", "selesai": "done", "done": "done",
    "berikutnya": "next", "next": "next", "lanjut": "next",
    "sebelumnya": "previous", "previous": "previous",
    "tambah": "add", "add": "add", "baru": "new", "new": "new",
    "edit": "edit", "ubah": "edit", "bagikan": "share", "share": "share",
    "unduh": "download", "download": "download",
    "unggah": "upload", "upload": "upload",
    "segarkan": "refresh", "refresh": "refresh",
    "pengaturan": "settings", "settings": "settings",
    "menu": "menu", "lainnya": "more", "more": "more",
    "opsi lainnya": "more", "more options": "more",
    "filter": "filter", "urutkan": "sort", "sort": "sort",
    "favorit": "favorite", "favorite": "favorite",
    "putar": "play", "play": "play", "jeda": "pause", "pause": "pause",
    "beranda": "home", "home": "home", "profil": "profile",
    "profile": "profile", "akun": "account", "account": "account",
    "notifikasi": "notifications", "notifications": "notifications",
    "hapus": "delete", "delete": "delete", "kirim": "send",
    "send": "send", "panggil": "call", "panggilan": "call", "call": "call",
    "izinkan": "allow", "allow": "allow", "tolak": "deny",
    "deny": "deny", "jangan izinkan": "deny", "don't allow": "deny",
    "ok": "ok", "setuju": "agree", "agree": "agree",
    "hapus semua": "clear-all", "clear all": "clear-all",
    "buka": "open", "open": "open", "update": "update",
    "perbarui": "update", "instal": "install", "install": "install",
    "pasang": "install",
}

# Alias dari potongan resource-id yang jelas.
RESOURCE_ALIASES = (
    ("url_bar", "address-bar"), ("address_bar", "address-bar"),
    ("omnibox", "address-bar"), ("search_src_text", "search"),
    ("back_button", "back"), ("btn_back", "back"),
    ("close_button", "close"), ("btn_close", "close"),
    ("more_options", "more"), ("overflow", "more"),
    ("add_button", "add"), ("btn_add", "add"), ("fab_add", "add"),
    ("new_chat", "new-chat"), ("compose", "compose"),
    ("shutter", "shutter"), ("capture_button", "shutter"),
    ("switch_camera", "switch-camera"), ("flip_camera", "switch-camera"),
    ("flash", "flash"), ("tab_count", "tabs"), ("tabs_button", "tabs"),
    ("menu_button", "menu"), ("settings_button", "settings"),
    ("profile", "profile"), ("avatar", "profile"),
    ("notification", "notifications"), ("backspace", "backspace"),
    ("delete_digit", "backspace"), ("dialpad", "dialpad"),
    ("keypad", "dialpad"), ("call_button", "call"), ("fab_call", "call"),
    ("btn_call", "call"), ("call_btn", "call"), ("dial_call", "call"),
    ("voice_call", "call"),
)


def package_kind(package: str, window_type: str = "") -> str:
    package = normalize(package)
    if window_type == "input_method" or "inputmethod" in package:
        return "keyboard"
    if "systemui" in package:
        return "system"
    if "launcher" in package:
        return "launcher"
    if package == "com.android.settings" or package.endswith(".settings"):
        return "settings"
    if "smart.caller" in package or "dialer" in package or "contacts" in package:
        return "phone"
    if "gallery" in package or "photos" in package:
        return "gallery"
    if "filemanager" in package or "documentsui" in package:
        return "files"
    if "chrome" in package or "browser" in package:
        return "browser"
    if "camera" in package:
        return "camera"
    if "messaging" in package or package.endswith(".mms"):
        return "messages"
    return ""



def _short_slug(title: str) -> str:
    slug = _slugify(title)
    return slug if slug != "item" and not re.fullmatch(r"e\d+", slug) else ""


def _parent_slug(element: Element) -> str:
    match = re.match(r"@(?:[a-z]+-)?(.+)$", element.parent_ref or "")
    return match.group(1) if match else ""


def _list_alias(element: Element, kind: str) -> str:
    leaf = _resource_leaf(element.node.resource_id)
    grid = element.node.role == "grid" or "grid" in leaf or "recycler" in leaf
    by_kind = {
        "launcher": "app-grid",
        "settings": "settings-list",
        "phone": "contact-list",
        "gallery": "media-grid",
        "files": "file-list",
        "system": "notification-list",
        "messages": "conversation-list",
    }
    if kind in by_kind:
        return by_kind[kind]
    if "chat" in leaf or "conversation" in leaf:
        return "chat-list"
    if "result" in leaf:
        return "results-list"
    return "grid" if grid else "list"


def _field_alias(element: Element, kind: str) -> str:
    node = element.node
    leaf = _resource_leaf(node.resource_id)
    text = " ".join(
        normalize(value)
        for value in (element.label, node.hint, element.subtitle, leaf)
    )
    if kind == "browser" or "url" in leaf or "address" in leaf or "omnibox" in leaf:
        return "address-bar"
    if node.password or "password" in text or "kata sandi" in text:
        return "password"
    if "email" in text or "surel" in text:
        return "email"
    if "username" in text or "nama pengguna" in text:
        return "username"
    if "phone" in text or "telepon" in text or "nomor hp" in text:
        return "phone-number"
    if "message" in text or "pesan" in text or leaf == "entry":
        return "message-input"
    if "name" in text or "nama" in text:
        return "name"
    if "address" in text or "alamat" in text:
        return "address"
    return "input"


def _row_alias(element: Element, kind: str, title: str) -> str:
    slug = _short_slug(title)
    leaf = _resource_leaf(element.node.resource_id)
    if kind == "launcher":
        return "app-" + slug if slug else "app-item"
    if kind == "settings":
        return "setting-" + slug if slug else "setting-item"
    if kind == "phone":
        return "contact-" + slug if slug else "contact-item"
    if kind == "gallery":
        if "album" in leaf or "album" in normalize(element.subtitle):
            return "album-" + slug if slug else "album-item"
        return "media-" + slug if slug else "media-item"
    if kind == "files":
        folder = "folder" in leaf or "direktori" in normalize(element.subtitle)
        prefix = "folder" if folder else "file"
        return prefix + "-" + slug if slug else prefix + "-item"
    if kind == "browser":
        return "link-" + slug if slug else "link-item"
    if kind == "messages":
        return "conversation-" + slug if slug else "conversation-item"
    if kind == "system":
        return "notification-" + slug if slug else "notification-item"
    return "item-" + slug if slug else "item"



def universal_alias(element: Element, max_bottom: int = 0) -> str:
    node = element.node
    package = normalize(node.package)
    leaf = _resource_leaf(node.resource_id)
    title = _title(element)
    title_norm = normalize(title)
    kind = package_kind(package, node.window_type)
    if kind == "keyboard" and node.clickable:
        if title_norm in {"enter", "masuk", "↵"}:
            return "key-enter"
        if title_norm in {"hapus", "delete", "⌫"} or "delete" in leaf:
            return "key-delete"
        if title_norm in {"spasi", "space"} or "space" in leaf:
            return "key-space"
        if "shift" in leaf or title_norm == "shift":
            return "key-shift"
        slug = _short_slug(title)
        return "key-" + slug if slug else "key"
    if kind == "browser" and ("url" in leaf or "address" in leaf or "omnibox" in leaf):
        return "address-bar"
    digit = re.match(r"^([0-9*#])(?:$|[^0-9])", title_norm)
    if kind == "phone" and node.clickable and digit:
        return "digit-" + {"*": "star", "#": "hash"}.get(digit.group(1), digit.group(1))
    # --- Jalur universal: alias tetap informatif tanpa aturan khusus.
    if node.scrollable and node.role in {"list", "grid", "scroll", "recyclerview"}:
        return _list_alias(element, kind)
    if node.editable:
        return _field_alias(element, kind)
    if not node.clickable and not node.long_clickable:
        return ""
    # Aksi anak memakai slug induk: install-x, call-x, delete-x.
    action = ACTION_LABELS.get(title_norm, "")
    parent_slug = _parent_slug(element)
    if action and parent_slug and action in {
        "install", "update", "open", "delete", "call", "send", "share",
        "download",
    }:
        return action + "-" + parent_slug
    for hint, alias in RESOURCE_ALIASES:
        if hint in leaf:
            return alias
    if node.role == "switch":
        slug = _short_slug(title)
        return "toggle-" + slug if slug else "toggle"
    # Tab bawah / tab eksplisit.
    top = node.bounds[1]
    if title and (
        node.role == "tab"
        or (
            max_bottom > 0
            and top >= 0.82 * max_bottom
            and node.bounds[3] - top <= 220
            and kind in {"launcher", "phone", "gallery", "files", "messages", "system", "camera"}
        )
    ):
        slug = _short_slug(title)
        if kind == "camera":
            return "mode-" + slug if slug else "mode"
        return "tab-" + slug if slug else "tab"
    if kind == "camera":
        if action:
            return action
        if "shutter" in leaf or "capture" in leaf:
            return "shutter"
        slug = _short_slug(title)
        return "camera-" + slug if slug else "camera-control"
    if node.role == "row":
        return _row_alias(element, kind, title)
    if action:
        return action
    slug = _short_slug(title)
    if slug:
        if kind == "launcher":
            return "app-" + slug
        if node.role == "image":
            return slug
        if node.role == "button":
            return slug
        return "item-" + slug
    if node.role == "image":
        return "icon"
    if node.role == "button":
        return "button"
    return ""



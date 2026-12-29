"""Alias semantik per aplikasi plus penomoran saat alias bertabrakan.

Alias Play Store bergantung konteks layar, bukan hanya bentuk baris:
baris aplikasi yang sama adalah @app-<slug> di beranda/rekomendasi,
@suggestion-<slug> di saran pencarian, dan @result-<slug> hanya bila
konteks hasil pencarian terdeteksi. Header query hasil adalah
@search-query dan tab bawah Telusuri adalah @tab-search bila ada
header/field pencarian lain, supaya ketiganya tidak berebut @search.
"""
from __future__ import annotations

import re
import unicodedata
from dataclasses import dataclass

from .fingerprint import normalize
from .alias_universal import ACTION_LABELS, package_kind, universal_alias
from .model import Element

SEARCH_WORDS = {"cari", "search", "telusuri", "find"}
SEND_WORDS = {"kirim", "send"}
INSTALL_WORDS = {"instal", "install", "pasang"}
PLAY_PACKAGE = "com.android.vending"
PLAY_PHRASES = ("telusuri google play", "search google play")
RELATED_PHRASES = ("terkait penelusuran", "related to your search")
SECTION_TITLES = {
    "terkait penelusuran",
    "related to your search",
    "hasil penelusuran",
    "search results",
    "telusuri google play",
    "search google play",
}
SEARCH_LEAVES = {
    "search",
    "search_bar",
    "search_box",
    "search_button",
    "search_container",
    "search_field",
    "search_input",
    "search_src_text",
}

def slugify(value: str, limit: int = 40) -> str:
    value = unicodedata.normalize("NFKD", value or "")
    value = value.encode("ascii", "ignore").decode("ascii").lower()
    value = re.sub(r"[^a-z0-9]+", "-", value).strip("-")
    return value[:limit].strip("-") or "item"


def _resource_leaf(resource_id: str) -> str:
    return normalize(resource_id.rsplit("/", 1)[-1].rsplit(":", 1)[-1])


def _title(element: Element) -> str:
    return element.label or re.split(r"\n| · ", element.subtitle, maxsplit=1)[0]


def _is_play(element: Element) -> bool:
    return normalize(element.node.package) == PLAY_PACKAGE


def _contains_any(text: str, phrases: tuple[str, ...]) -> bool:
    return any(phrase in text for phrase in phrases)


def _results_marker(element: Element) -> bool:
    """Penanda konteks hasil pencarian pada satu elemen Play Store.

    Label persis "Telusuri Google Play" adalah search bar beranda,
    bukan header hasil; frasa itu baru penanda hasil bila ada di
    subtitle header atau label header yang juga memuat query.
    """
    if not _is_play(element):
        return False
    label = normalize(element.label)
    subtitle = normalize(element.subtitle)
    if _contains_any(label, RELATED_PHRASES) or _contains_any(
        subtitle, RELATED_PHRASES
    ):
        return True
    if _contains_any(subtitle, PLAY_PHRASES):
        return True
    if _contains_any(label, PLAY_PHRASES) and label not in PLAY_PHRASES:
        return True
    # Header hasil PUBG live: label query polos pada resource search
    # di area atas, tanpa frasa Play/terkait yang terlihat.
    leaf = _resource_leaf(element.node.resource_id)
    return bool(
        not element.node.editable
        and leaf in SEARCH_LEAVES
        and label
        and label not in SEARCH_WORDS
        and label not in PLAY_PHRASES
        and element.node.bounds[1] < 400
    )


def play_results_context(elements: list[Element] | tuple[Element, ...]) -> bool:
    return any(_results_marker(element) for element in elements)


def _search_evidence(element: Element) -> bool:
    """Bukti elemen editable memang field pencarian.

    Editable Play Store tidak otomatis search: harus ada bukti dari
    resource, label, hint, atau subtitle.
    """
    node = element.node
    leaf = _resource_leaf(node.resource_id)
    if leaf in SEARCH_LEAVES or "search" in leaf:
        return True
    texts = [
        normalize(element.label),
        normalize(node.hint),
        normalize(element.subtitle),
    ]
    for text in texts:
        words = set(re.split(r"[^a-z0-9]+", text)) - {""}
        if words & SEARCH_WORDS:
            return True
        if _contains_any(text, PLAY_PHRASES) or "cari aplikasi" in text:
            return True
        if "search apps" in text or "atau cari" in text or "or search" in text:
            return True
    return False


def _is_search_field(element: Element) -> bool:
    return element.node.editable and _search_evidence(element)


def _is_header_query(element: Element, results: bool) -> bool:
    if not _is_play(element) or element.node.editable:
        return False
    label = normalize(element.label)
    subtitle = normalize(element.subtitle)
    if _contains_any(subtitle, PLAY_PHRASES):
        return True
    if _contains_any(label, PLAY_PHRASES) and label not in PLAY_PHRASES:
        return True
    leaf = _resource_leaf(element.node.resource_id)
    return bool(
        (results or element.node.bounds[1] < 400)
        and leaf in SEARCH_LEAVES
        and label
        and label not in SEARCH_WORDS
        and label not in PLAY_PHRASES
    )


def _is_tab_candidate(element: Element, max_bottom: int) -> bool:
    if not _is_play(element) or element.node.editable:
        return False
    if normalize(_title(element)) not in {"telusuri", "search"}:
        return False
    leaf = _resource_leaf(element.node.resource_id)
    if "tab" in leaf or element.node.role == "tab":
        return True
    top = element.node.bounds[1]
    return max_bottom > 0 and top >= 0.7 * max_bottom


def _is_other_search(element: Element, results: bool, max_bottom: int) -> bool:
    """Header/field/bar pencarian selain tab bawah."""
    if _is_tab_candidate(element, max_bottom):
        return False
    if _is_search_field(element) or _is_header_query(element, results):
        return True
    if element.node.editable:
        return False
    label = normalize(element.label)
    subtitle = normalize(element.subtitle)
    leaf = _resource_leaf(element.node.resource_id)
    return bool(
        label in SEARCH_WORDS
        or label in PLAY_PHRASES
        or "atau cari" in label
        or "or search" in label
        or "cari aplikasi" in subtitle
        or "search apps" in subtitle
        or (leaf in SEARCH_LEAVES and "filter" not in leaf and "chip" not in leaf)
    )


@dataclass(frozen=True)
class SnapshotContext:
    play_results: bool = False
    play_suggestions: bool = False
    has_search_other: bool = False
    max_bottom: int = 0


def context_for(elements: list[Element] | tuple[Element, ...]) -> SnapshotContext:
    max_bottom = max((element.node.bounds[3] for element in elements), default=0)
    results = play_results_context(elements)
    field_open = any(_is_play(e) and _is_search_field(e) for e in elements)
    return SnapshotContext(
        play_results=results,
        play_suggestions=field_open and not results,
        has_search_other=any(
            _is_other_search(e, results, max_bottom) for e in elements
        ),
        max_bottom=max_bottom,
    )


def base_alias(element: Element, context: SnapshotContext | None = None) -> str:
    """Alias dasar satu elemen; string kosong berarti pakai ref generik."""
    if context is None:
        context = SnapshotContext(max_bottom=element.node.bounds[3])
    node = element.node
    package = normalize(node.package)
    leaf = _resource_leaf(node.resource_id)
    label = normalize(element.label)
    subtitle = normalize(element.subtitle)
    title = _title(element)
    title_norm = normalize(title)
    words = set(re.split(r"[^a-z0-9]+", label)) - {""}
    kind = package_kind(package, node.window_type)

    if kind in {"keyboard", "browser"} or (
        kind == "phone" and re.match(r"^[0-9*#](?:$|[^0-9])", title_norm)
    ):
        universal = universal_alias(element, context.max_bottom)
        if universal and (
            kind == "keyboard"
            or universal == "address-bar"
            or universal.startswith("digit-")
        ):
            return universal

    if _is_play(element):
        if context.has_search_other and _is_tab_candidate(
            element, context.max_bottom
        ):
            return "tab-search"
        if _is_header_query(element, context.play_results):
            return "search-query"

    # Tombol filter pencarian (resource search_filter_*) bukan kolom
    # pencarian dan tidak boleh merebut alias @search dari field-nya.
    search_label = (
        label in SEARCH_WORDS
        or title_norm in SEARCH_WORDS
        or label in PLAY_PHRASES
        or "atau cari" in label
        or "or search" in label
        or _contains_any(subtitle, PLAY_PHRASES)
        or "cari aplikasi" in subtitle
        or "search apps" in subtitle
    )
    if "filter" not in leaf and "chip" not in leaf and (
        leaf in SEARCH_LEAVES
        or "search" in leaf
        or search_label
        or (node.editable and _search_evidence(element))
        or (node.editable and words & SEARCH_WORDS)
    ):
        # Editable tanpa bukti pencarian tidak sampai sini: label
        # query polos dan resource generik bukan bukti.
        if node.editable and not _search_evidence(element):
            pass
        else:
            return "search"
    if package == "com.whatsapp":
        if leaf in {"entry", "message_entry", "conversation_entry"} or label in {
            "ketik pesan",
            "type a message",
            "message",
        }:
            return "message-input"
        if leaf == "send" or label in SEND_WORDS:
            return "send"
        if node.scrollable and leaf in {"list", "chat_list", "conversations"}:
            return "chat-list"
        if node.clickable and title and node.role == "row":
            return "chat-" + slugify(title)
    if package == PLAY_PACKAGE:
        for prefix in ("@result-", "@app-", "@suggestion-"):
            if title_norm in INSTALL_WORDS and element.parent_ref.startswith(prefix):
                return "install-" + element.parent_ref.removeprefix(prefix)
        app_row = bool(element.label) or "\n" in element.subtitle or " · " in element.subtitle
        suggestion_row = context.play_suggestions and node.role in {
            "row",
            "text",
            "button",
        }
        width = node.bounds[2] - node.bounds[0]
        if (
            node.clickable
            and title
            and (node.role == "row" or suggestion_row)
            and app_row
            and title_norm not in INSTALL_WORDS | {"buka", "open"}
            and title_norm not in SECTION_TITLES
            and title_norm not in SEARCH_WORDS
            and (node.role == "row" or width == 0 or width >= 300)
        ):
            if context.play_results:
                return "result-" + slugify(title)
            if context.play_suggestions:
                return "suggestion-" + slugify(title)
            return "app-" + slugify(title)
    if label in SEND_WORDS:
        return "send"
    return universal_alias(element, context.max_bottom)


def _unique(alias: str, used: set[str]) -> str:
    if alias not in used:
        return alias
    match = re.match(r"^(.*)\.(\d+)$", alias)
    if match:
        stem, number = match.group(1), int(match.group(2)) + 1
    else:
        stem, number = alias, 2
    candidate = f"{stem}.{number}"
    while candidate in used:
        number += 1
        candidate = f"{stem}.{number}"
    return candidate


_CONTAINER_ACTIONS = {
    "install", "update", "open", "delete", "call", "send", "share",
    "download",
}
_OWNER_PREFIXES = (
    "result-", "app-", "suggestion-", "chat-", "setting-", "contact-",
    "conversation-", "notification-", "file-", "folder-", "media-",
    "album-",
)


def _action_of(element: Element) -> str:
    action = ACTION_LABELS.get(normalize(element.label), "")
    if action in _CONTAINER_ACTIONS:
        return action
    action = ACTION_LABELS.get(normalize(_title(element)), "")
    return action if action in _CONTAINER_ACTIONS else ""


def _container_actions(
    elements: list[Element], provisional: list[str]
) -> dict[int, str]:
    """Petakan aksi label ke wadah klikabel terdekat.

    Play Store hasil pencarian: row hasil > row klikabel tanpa label
    > view "Instal" > text "Instal". Alias @install-<slug> harus
    menempel ke row klikabel tengah, bukan hilang jadi @item/@eN.
    Row hasil sendiri tidak boleh ditimpa alias install.
    """
    actions: dict[int, str] = {}
    for index, element in enumerate(elements):
        action = _action_of(element)
        if not action:
            continue
        candidate = index if element.node.clickable else -1
        parent = element.parent_index
        while candidate < 0 and 0 <= parent < len(elements):
            if elements[parent].node.clickable:
                candidate = parent
            parent = elements[parent].parent_index
        if candidate < 0 or candidate in actions:
            continue
        if candidate != index and provisional[candidate].startswith(
            _OWNER_PREFIXES
        ):
            continue
        actions[candidate] = action
    return actions


def assign_aliases(elements: list[Element]) -> list[Element]:
    """Beri internal_id e1.. dan alias unik per snapshot.

    Alias install-<slug> dihitung sesudah parent_ref final, jadi
    elemen install diproses pada fase kedua. Ref hasil dijamin unik:
    tabrakan diberi nomor dan invariant-nya di-assert.
    """
    context = context_for(elements)
    provisional = [base_alias(element, context) for element in elements]
    container_actions = _container_actions(elements, provisional)
    deferred = [index in container_actions for index in range(len(elements))]
    bases = [
        "" if is_deferred else provisional[index]
        for index, is_deferred in enumerate(deferred)
    ]
    counts: dict[str, int] = {}
    for base in bases:
        if base:
            counts[base] = counts.get(base, 0) + 1
    editable_search_count = sum(
        1
        for element, base in zip(elements, bases)
        if base == "search" and element.node.editable
    )

    used: set[str] = {f"e{index}" for index in range(1, len(elements) + 1)}
    seen: dict[str, int] = {}
    search_editable_seen = 0
    search_other_seen = 0
    assigned: list[Element | None] = [None] * len(elements)

    def numbered(base: str, element: Element) -> str:
        nonlocal search_editable_seen, search_other_seen
        seen[base] = seen.get(base, 0) + 1
        if counts.get(base, 1) == 1:
            alias = base
        elif base in {"shutter", "call", "backspace", "address-bar",
                      "message-input", "send"}:
            # Alias peran tunggal: kemunculan pertama polos
            # (@shutter, bukan @shutter.1), sisanya bernomor.
            alias = base if seen[base] == 1 else f"{base}.{seen[base]}"
        elif base == "search" and editable_search_count:
            if element.node.editable:
                search_editable_seen += 1
                alias = (
                    "search"
                    if search_editable_seen == 1
                    else f"search.{search_editable_seen}"
                )
            else:
                search_other_seen += 1
                # Nomor elemen search non-editable mulai sesudah semua
                # field editable, jadi dua editable + tab tidak
                # menghasilkan @search.2 ganda.
                alias = f"search.{editable_search_count + search_other_seen}"
        else:
            alias = f"{base}.{seen[base]}"
        return _unique(alias, used)

    for index, (element, base) in enumerate(zip(elements, bases)):
        if deferred[index]:
            continue
        alias = numbered(base, element) if base else ""
        if alias:
            used.add(alias)
        assigned[index] = element.with_refs(f"e{index + 1}", alias, "")

    def parent_ref_of(index: int, element: Element) -> str:
        if 0 <= element.parent_index < len(assigned):
            parent = assigned[element.parent_index]
            if parent is not None:
                return parent.ref
        if element.parent_path:
            wanted = element.parent_path[-1]
            for candidate in assigned:
                if candidate is not None and _title(candidate) == wanted:
                    return candidate.ref
        return ""

    # Fase kedua: aksi wadah dari slug pemilik yang sudah final.
    deferred_bases: dict[int, str] = {}
    deferred_counts: dict[str, int] = {}
    for index, element in enumerate(elements):
        if not deferred[index]:
            continue
        action = container_actions[index]
        owner = ""
        parent = element.parent_index
        while 0 <= parent < len(elements) and not owner:
            ancestor = assigned[parent]
            alias = ancestor.alias if ancestor is not None else ""
            for prefix in ("result-", "app-", "suggestion-"):
                if alias.startswith(prefix):
                    owner = alias.removeprefix(prefix)
                    break
            if not owner:
                title = _title(elements[parent])
                if title and normalize(title) not in ACTION_LABELS:
                    owner = slugify(title)
            parent = elements[parent].parent_index
        base = f"{action}-{owner}" if owner else action
        deferred_bases[index] = base
        deferred_counts[base] = deferred_counts.get(base, 0) + 1
    deferred_seen: dict[str, int] = {}
    for index, element in enumerate(elements):
        if not deferred[index]:
            continue
        base = deferred_bases[index]
        alias = ""
        if base:
            deferred_seen[base] = deferred_seen.get(base, 0) + 1
            if deferred_counts.get(base, 1) == 1:
                alias = _unique(base, used)
            else:
                alias = _unique(f"{base}.{deferred_seen[base]}", used)
            used.add(alias)
        assigned[index] = element.with_refs(f"e{index + 1}", alias, "")

    result: list[Element] = []
    for index, element in enumerate(assigned):
        assert element is not None
        parent_ref = ""
        if 0 <= element.parent_index < len(assigned) and element.parent_index != index:
            parent = assigned[element.parent_index]
            if parent is not None:
                parent_ref = parent.ref
        elif element.parent_path:
            parent_ref = parent_ref_of(index, element)
        result.append(element.with_parent_ref(parent_ref))

    refs = [element.ref for element in result]
    assert len(set(refs)) == len(refs), f"ref tidak unik: {refs}"
    return result

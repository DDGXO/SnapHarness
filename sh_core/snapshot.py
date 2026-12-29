"""Pemangkasan tree menjadi snapshot ringkas dan rendering teksnya."""
from __future__ import annotations

from dataclasses import replace

from .alias import assign_aliases
from .fingerprint import core_key
from .model import Element, Node, Snapshot
from .redact import display_ref, safe_text


GENERIC_CHILD_LABELS = {
    "mengobrol",
    "chat",
    "tutup",
    "close",
    "dismiss",
    "instal",
    "install",
    "pasang",
    "buka",
    "open",
}

MAX_RENDER_TEXT = 120


def _subtitle(node: Node) -> str:
    """Konteks anak yang bermakna, termasuk foto kontak yang klikabel.

    Baris saran WhatsApp tidak punya teks judul sendiri: nama kontak ada
    di content-desc foto, sedangkan tombolnya hanya bertuliskan kata
    generik "Mengobrol". Label generik itu tidak boleh menjadi judul.
    """
    parts: list[str] = []

    def collect(child: Node, depth: int) -> None:
        if depth > 4 or len(parts) >= 4 or child.editable:
            return
        # Anak klikabel yang masih punya anak adalah sub-baris sendiri;
        # jangan seret judulnya ke subtitle wadah di atasnya.
        if child.clickable and child.children:
            return
        label = child.label
        if (
            label
            and label != node.label
            and label.casefold() not in GENERIC_CHILD_LABELS
            and label not in parts
        ):
            parts.append(label)
        for grandchild in child.children:
            collect(grandchild, depth + 1)

    for child in node.children:
        collect(child, 0)
    return " · ".join(parts[:4])


def _own_key(node: Node, subtitle: str) -> str:
    if node.label:
        return node.label
    if subtitle:
        return subtitle.split(" · ", 1)[0]
    return node.resource_id or node.class_name


def _keep(node: Node) -> bool:
    if not node.visible:
        return False
    if node.interactive:
        return True
    return bool(node.label)


def flatten(root: Node) -> list[Element]:
    """Ratakan tree; teks anak baris klikabel digabung jadi subtitle."""
    elements: list[Element] = []

    def walk(node: Node, parent_path: tuple[str, ...], parent_index: int) -> None:
        if not node.visible:
            return
        kept = _keep(node)
        subtitle = _subtitle(node)
        own_key = _own_key(node, subtitle)
        child_path = parent_path
        child_parent_index = parent_index
        if kept:
            child_parent_index = len(elements)
            elements.append(
                Element(
                    node=node,
                    parent_path=parent_path,
                    subtitle=subtitle if node.interactive or not parent_path else "",
                    parent_index=parent_index,
                )
            )
            child_path = parent_path + (own_key,)
        for child in node.children:
            # Cermin TreeMapper.java: hanya anak berteks yang dianggap
            # sudah masuk subtitle induk. View ber-content-desc
            # "Instal" di Play Store harus tetap jadi elemen supaya
            # alias wadah dan gerbang konfirmasi bisa melihatnya.
            if kept and node.interactive and not child.interactive and child.text:
                continue
            walk(child, child_path, child_parent_index)

    walk(root, (), -1)
    # Buang root wadah tanpa label yang tidak interaktif, lalu petakan
    # ulang parent_index ke posisi sesudah pemangkasan.
    kept_old = [
        index
        for index, element in enumerate(elements)
        if element.node.interactive or element.label
    ]
    index_map = {old: new for new, old in enumerate(kept_old)}
    return [
        replace(
            elements[old],
            parent_index=index_map.get(elements[old].parent_index, -1),
        )
        for old in kept_old
    ]


def build_snapshot(
    root: Node,
    generation: int,
    window: str = "",
    session: str = "",
    state: dict | None = None,
) -> Snapshot:
    elements = assign_aliases(flatten(root))
    merged_state = {
        "package": root.package,
        "window": window or "unknown",
        "keyboard": "unknown",
        "orientation": "unknown",
        "screen": "unknown",
        "lock": "unknown",
    }
    if state:
        merged_state.update(state)
    return Snapshot(
        package=root.package,
        generation=generation,
        elements=tuple(elements),
        window=window,
        session=session,
        state=merged_state,
    )


def snapshot_signature(snapshot: Snapshot) -> tuple:
    """Signature settle: identitas elemen tanpa bounds/fokus.

    Daftar bergeser atau fokus pindah adalah perubahan ringan, bukan
    bukti aksi mencapai tujuannya.
    """
    return (
        snapshot.package,
        tuple(sorted((snapshot.state or {}).items())),
        tuple(
            (
                core_key(element),
                element.node.enabled,
                element.node.checked,
                element.node.selected,
            )
            for element in snapshot.elements
        ),
    )


def _actions(element: Element) -> list[str]:
    node = element.node
    actions = []
    if node.clickable or "click" in node.actions:
        actions.append("tap")
    if node.long_clickable or "long_click" in node.actions:
        actions.append("longpress")
    if node.editable or "set_text" in node.actions:
        actions.append("fill")
    if node.scrollable or "scroll" in node.actions:
        actions.append("scroll")
        actions.append("swipe")
    return actions


def quote_text(value: str) -> str:
    """Escape dan batasi label/subtitle untuk render satu baris.

    Newline dan tanda kutip di-escape supaya satu elemen tetap satu
    baris snapshot; teks panjang dipotong dengan penanda ….
    """
    text = value or ""
    if len(text) > MAX_RENDER_TEXT:
        text = text[: MAX_RENDER_TEXT - 1] + "…"
    return (
        text.replace("\\", "\\\\")
        .replace('"', '\\"')
        .replace("\n", "\\n")
        .replace("\r", "\\r")
        .replace("\t", "\\t")
    )


def render(snapshot: Snapshot, redacted: bool = False) -> str:
    state = snapshot.state or {}
    lines = [f"layar: {snapshot.package} gen={snapshot.generation}"]
    if snapshot.session:
        lines[0] += f" session={snapshot.session}"
    window = state.get("window") or snapshot.window
    if window:
        lines[0] += f" window={window}"
    for key in ("keyboard", "orientation", "screen", "lock"):
        lines[0] += f" {key}={state.get(key, 'unknown')}"
    if redacted:
        lines[0] += " redacted=true"
    by_ref = {element.ref: element for element in snapshot.elements}
    for element in snapshot.elements:
        node = element.node
        role = node.role or node.class_name.rsplit(".", 1)[-1].lower() or "node"
        label = "[redacted]" if node.password else element.label
        subtitle = element.subtitle
        if redacted:
            label = safe_text(label)
            subtitle = safe_text(subtitle)
        line = f'{display_ref(element, redacted)} {role} "{quote_text(label)}"'
        if subtitle:
            line += f' sub="{quote_text(subtitle)}"'
        if element.parent_ref:
            parent = by_ref.get(element.parent_ref)
            parent_ref = (
                display_ref(parent, redacted) if parent is not None
                else element.parent_ref
            )
            line += f" parent={parent_ref}"
        if node.window_type and node.window_type != "application":
            line += f" win={node.window_type}"
        if node.resource_id and not redacted:
            leaf = node.resource_id.rsplit("/", 1)[-1].rsplit(":", 1)[-1]
            if leaf:
                line += f" res={leaf}"
        states = []
        if node.focused:
            states.append("focused")
        if not node.enabled:
            states.append("disabled")
        if node.checked is not None:
            states.append("checked" if node.checked else "unchecked")
        if node.selected:
            states.append("selected")
        if node.password:
            states.append("password")
        if states:
            line += " " + " ".join(states)
        actions = _actions(element)
        if actions:
            line += " [" + ",".join(actions) + "]"
        lines.append(line)
    return "\n".join(lines)

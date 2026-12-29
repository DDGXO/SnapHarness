"""Fixture tree WhatsApp dan Play Store untuk tes dan mode demo."""
from __future__ import annotations

from .model import Node


def _row(package: str, label: str, sub: str, top: int, extra=()) -> Node:
    return Node(
        package=package,
        role="row",
        text=label,
        bounds=(0, top, 720, top + 120),
        clickable=True,
        actions=frozenset({"click"}),
        children=(
            Node(package=package, role="text", text=label, bounds=(80, top, 600, top + 50)),
            Node(package=package, role="text", text=sub, bounds=(80, top + 50, 600, top + 100)),
        )
        + tuple(extra),
    )


def whatsapp_tree() -> Node:
    return Node(
        package="com.whatsapp",
        role="window",
        bounds=(0, 0, 720, 1640),
        children=(
            Node(package="com.whatsapp", role="text", text="WhatsApp", bounds=(0, 0, 400, 80)),
            Node(
                package="com.whatsapp",
                resource_id="com.whatsapp:id/search",
                role="button",
                content_desc="Cari",
                bounds=(600, 0, 720, 80),
                clickable=True,
                actions=frozenset({"click"}),
            ),
            Node(
                package="com.whatsapp",
                resource_id="com.whatsapp:id/list",
                role="list",
                bounds=(0, 80, 720, 1500),
                scrollable=True,
                actions=frozenset({"scroll"}),
                children=(
                    _row("com.whatsapp", "Mancing Indonesia", "Besok berangkat", 80),
                    _row("com.whatsapp", "Keluarga", "Sudah makan?", 200),
                ),
            ),
            Node(package="com.whatsapp", role="image", bounds=(0, 1500, 720, 1640)),
        ),
    )


def _suggested_contact(name: str, top: int) -> Node:
    """Baris saran kontak WhatsApp: judul hanya ada di foto klikabel."""
    return Node(
        package="com.whatsapp",
        resource_id="com.whatsapp:id/suggested_contacts_list_item_container",
        role="row",
        bounds=(0, top, 720, top + 152),
        clickable=True,
        actions=frozenset({"click"}),
        children=(
            Node(
                package="com.whatsapp",
                resource_id="com.whatsapp:id/suggested_contacts_list_item_photo",
                role="image",
                content_desc=name,
                bounds=(20, top + 24, 124, top + 128),
                clickable=True,
                actions=frozenset({"click"}),
            ),
            Node(
                package="com.whatsapp",
                resource_id="com.whatsapp:id/suggested_contacts_list_item_chat_button",
                role="button",
                text="Mengobrol",
                content_desc="Mengobrol",
                bounds=(404, top + 28, 612, top + 124),
                clickable=True,
                actions=frozenset({"click"}),
            ),
            Node(
                package="com.whatsapp",
                resource_id="com.whatsapp:id/suggested_contacts_list_item_dismiss_button",
                role="image",
                content_desc="Tutup",
                bounds=(636, top + 40, 708, top + 112),
                clickable=True,
                actions=frozenset({"click"}),
            ),
        ),
    )


def whatsapp_suggested_tree() -> Node:
    return Node(
        package="com.whatsapp",
        role="window",
        bounds=(0, 0, 720, 1640),
        children=(
            Node(
                package="com.whatsapp",
                resource_id="com.whatsapp:id/list",
                role="list",
                bounds=(0, 80, 720, 1500),
                scrollable=True,
                actions=frozenset({"scroll"}),
                children=(
                    _suggested_contact("Mala", 581),
                    _suggested_contact("Adit", 733),
                    _suggested_contact("Pandu", 885),
                ),
            ),
        ),
    )


def _play_tab(label: str, left: int, selected: bool = False) -> Node:
    return Node(
        package="com.android.vending",
        role="button",
        text=label,
        bounds=(left, 1500, left + 180, 1640),
        clickable=True,
        selected=selected,
        actions=frozenset({"click"}),
    )


def play_store_tree() -> Node:
    """Hasil pencarian Play Store: header query, baris hasil, tab bawah."""
    install = Node(
        package="com.android.vending",
        role="button",
        text="Instal",
        bounds=(520, 220, 700, 300),
        clickable=True,
        actions=frozenset({"click"}),
    )
    header = Node(
        package="com.android.vending",
        resource_id="com.android.vending:id/search_box",
        role="row",
        text="Black Beacon",
        bounds=(0, 0, 720, 100),
        clickable=True,
        actions=frozenset({"click"}),
        children=(
            Node(
                package="com.android.vending",
                role="text",
                text="Telusuri Google Play",
                bounds=(80, 50, 600, 100),
            ),
        ),
    )
    return Node(
        package="com.android.vending",
        role="window",
        bounds=(0, 0, 720, 1640),
        children=(
            header,
            _row("com.android.vending", "Black Beacon", "Game RPG", 120, extra=(install,)),
            _row("com.android.vending", "WhatsApp Messenger", "Komunikasi", 260),
            _row("com.android.vending", "Facebook", "Sosial", 380),
            _play_tab("Game", 0),
            _play_tab("Telusuri", 180, selected=True),
        ),
    )


def play_store_home_tree() -> Node:
    """Beranda Play Store: search bar, rekomendasi aplikasi, tab bawah."""
    return Node(
        package="com.android.vending",
        role="window",
        bounds=(0, 0, 720, 1640),
        children=(
            Node(
                package="com.android.vending",
                resource_id="com.android.vending:id/search_box",
                role="row",
                text="Telusuri Google Play",
                bounds=(24, 24, 696, 124),
                clickable=True,
                actions=frozenset({"click"}),
            ),
            _row("com.android.vending", "Facebook", "Sosial", 200),
            _row("com.android.vending", "WhatsApp Messenger", "Komunikasi", 340),
            _play_tab("Game", 0, selected=True),
            _play_tab("Telusuri", 180),
        ),
    )


def play_store_suggestions_tree() -> Node:
    """Saran pencarian Play Store: field editable plus baris saran."""
    return Node(
        package="com.android.vending",
        role="window",
        bounds=(0, 0, 720, 1640),
        children=(
            Node(
                package="com.android.vending",
                resource_id="com.android.vending:id/search_box",
                role="textfield",
                text="Facebook",
                hint="Telusuri Google Play",
                bounds=(0, 0, 720, 100),
                editable=True,
                focused=True,
                actions=frozenset({"set_text"}),
            ),
            _row("com.android.vending", "Facebook", "", 120),
            _row("com.android.vending", "Facebook Lite", "", 240),
            _row("com.android.vending", "Facebook Messenger", "", 360),
        ),
    )


def whatsapp_search_bar_tree() -> Node:
    """Daftar chat WhatsApp dengan baris pencarian belum terbuka."""
    return Node(
        package="com.whatsapp",
        role="window",
        bounds=(0, 0, 720, 1640),
        children=(
            Node(
                package="com.whatsapp",
                resource_id="com.whatsapp:id/list",
                role="list",
                bounds=(0, 80, 720, 1500),
                scrollable=True,
                actions=frozenset({"scroll"}),
                children=(
                    Node(
                        package="com.whatsapp",
                        resource_id="com.whatsapp:id/search_bar",
                        role="row",
                        text="Tanya Meta AI atau cari",
                        bounds=(24, 96, 696, 200),
                        clickable=True,
                        actions=frozenset({"click"}),
                    ),
                    _row("com.whatsapp", "Keluarga", "Sudah makan?", 220),
                ),
            ),
        ),
    )


def whatsapp_search_open_tree() -> Node:
    """Pencarian WhatsApp terbuka: field editable plus tombol filter."""
    def filter_button(label: str, left: int) -> Node:
        return Node(
            package="com.whatsapp",
            resource_id="com.whatsapp:id/search_filter_chip",
            role="button",
            text=label,
            bounds=(left, 220, left + 180, 300),
            clickable=True,
            actions=frozenset({"click"}),
        )

    return Node(
        package="com.whatsapp",
        role="window",
        bounds=(0, 0, 720, 1640),
        children=(
            Node(
                package="com.whatsapp",
                resource_id="com.whatsapp:id/search_src_text",
                role="textfield",
                text="Tanya Meta AI atau cari",
                bounds=(24, 96, 696, 200),
                clickable=True,
                editable=True,
                focused=True,
                actions=frozenset({"click", "set_text"}),
            ),
            filter_button("Belum dibaca", 24),
            filter_button("Foto", 220),
            filter_button("Video", 420),
        ),
    )

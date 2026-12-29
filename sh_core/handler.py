"""Penangan request daemon versi host: ref-store + executor + makro.

Daemon Android memakai protokol yang sama; provider tree dan executor
di sana berasal dari AccessibilityService. Respons ok hanya keluar
bila aksi terbukti: wait yang tidak tercapai adalah timeout, tap
tanpa perubahan bermakna adalah action_unverified, dan snapshot
kosong adalah accessibility_unavailable.
"""
from __future__ import annotations

import time
import uuid
from typing import Callable

from . import protocol
from .alias import play_results_context
from .executor import ActionError, Executor
from .fingerprint import normalize
from .macro import AmbiguousMatch, MacroNotFound, scroll_until
from .query import best_unique, query_matches
from .safety import confirmed, detected_action
from .model import Element, Node, Snapshot
from .refstore import RefStore, StaleRef
from .snapshot import flatten, render, snapshot_signature
from .waiter import condition_met, matches_text, wait_until

TreeProvider = Callable[[], Node]

PACKAGE_FOR_TARGET = {
    "whatsapp": "com.whatsapp",
    "playstore": "com.android.vending",
    "play store": "com.android.vending",
    "chrome": "com.android.chrome",
    "browser": "com.android.chrome",
    "settings": "com.android.settings",
    "pengaturan": "com.android.settings",
    "gallery": "com.gallery20",
    "galeri": "com.gallery20",
    "camera": "com.transsion.camera",
    "kamera": "com.transsion.camera",
    "files": "com.transsion.filemanagerx",
    "file": "com.transsion.filemanagerx",
    "contacts": "com.sh.smart.caller",
    "kontak": "com.sh.smart.caller",
    "dialer": "com.sh.smart.caller",
    "telepon": "com.sh.smart.caller",
    "phone": "com.sh.smart.caller",
    "messages": "com.google.android.apps.messaging",
    "pesan": "com.google.android.apps.messaging",
}


class WaitTimeout(Exception):
    def __init__(self, snapshot: Snapshot):
        super().__init__("kondisi tidak tercapai sebelum deadline")
        self.snapshot = snapshot


class ActionUnverified(Exception):
    def __init__(self, snapshot: Snapshot):
        super().__init__("aksi tidak terbukti mengubah layar")
        self.snapshot = snapshot


class ConfirmationRequired(Exception):
    def __init__(self, action: str, snapshot: Snapshot):
        super().__init__(f"aksi {action} butuh confirm={action!r}")
        self.action = action
        self.snapshot = snapshot


class AccessibilityUnavailable(Exception):
    def __init__(self, snapshot: Snapshot | None = None):
        super().__init__("root aksesibilitas tidak tersedia atau kosong")
        self.snapshot = snapshot


def package_for_target(target: str) -> str:
    return PACKAGE_FOR_TARGET.get(target.strip().casefold(), target)


class DaemonHandler:
    def __init__(
        self,
        tree_provider: TreeProvider,
        executor: Executor,
        session: str | None = None,
        port: int = 49321,
        wait_timeout_s: float = 5.0,
        open_timeout_s: float = 8.0,
        action_timeout_s: float = 2.5,
        poll_interval_s: float = 0.05,
        verify_tap: bool = True,
    ):
        self.tree_provider = tree_provider
        self.executor = executor
        self.session = session or uuid.uuid4().hex[:8]
        self.port = port
        self.wait_timeout_s = wait_timeout_s
        self.open_timeout_s = open_timeout_s
        self.action_timeout_s = action_timeout_s
        self.poll_interval_s = poll_interval_s
        self.verify_tap = verify_tap
        self.store = RefStore(session=self.session)
        self._redacted = False

    # -- snapshot -----------------------------------------------------
    def _capture_raw(self) -> Snapshot:
        return self.store.capture(self.tree_provider())

    def _capture(self) -> Snapshot:
        snapshot = self._capture_raw()
        if not snapshot.elements:
            raise AccessibilityUnavailable(snapshot)
        return snapshot

    def _error(self, request_id, code: str, message: str,
               snapshot: Snapshot | None = None) -> dict:
        return protocol.error(
            request_id,
            code,
            message,
            render(snapshot, redacted=self._redacted) if snapshot is not None else "",
            session=self.session,
            generation=(
                snapshot.generation if snapshot is not None
                else self.store.generation
            ),
        )

    def _ok(self, request_id, snapshot: Snapshot, **extra) -> dict:
        return protocol.ok(
            request_id,
            snapshot.generation,
            render(snapshot, redacted=self._redacted),
            session=self.session,
            **extra,
        )

    # -- penantian ----------------------------------------------------
    def _settle(self, deadline: float) -> Snapshot:
        """Poll sampai dua signature identik; snapshot transisi sangat
        kecil (<=5 ref) butuh tiga polling identik sebelum diterima."""
        last: Snapshot | None = None
        identical = 0
        previous = None
        while True:
            snapshot = self._capture_raw()
            signature = snapshot_signature(snapshot)
            identical = identical + 1 if signature == previous else 1
            previous = signature
            last = snapshot
            needed = 3 if len(snapshot.elements) <= 5 else 2
            if identical >= needed or time.monotonic() >= deadline:
                return last
            time.sleep(self.poll_interval_s)

    def _after(self, message: dict) -> Snapshot:
        wait = message.get("wait")
        if wait:
            snapshot, met = wait_until(
                self._capture_raw,
                dict(wait),
                timeout_s=self.wait_timeout_s,
                interval_s=self.poll_interval_s,
            )
            if not met:
                raise WaitTimeout(snapshot)
            if not snapshot.elements:
                raise AccessibilityUnavailable(snapshot)
            return snapshot
        snapshot = self._settle(time.monotonic() + self.action_timeout_s)
        if not snapshot.elements:
            raise AccessibilityUnavailable(snapshot)
        return snapshot

    @staticmethod
    def _search_field_open(snapshot: Snapshot) -> bool:
        return any(
            e.node.editable and e.alias.startswith("search")
            for e in snapshot.elements
        )

    def _meaningful_tap_change(
        self, target: Element, before: Snapshot, after: Snapshot
    ) -> bool:
        if before.package != after.package:
            return True
        if target.alias.startswith("search") and not target.node.editable:
            return self._search_field_open(after)
        if target.node.editable:
            focused = after.find(target.ref)
            if focused is not None and focused.node.focused:
                return True
        return snapshot_signature(after) != snapshot_signature(before)

    def _verify_tap(
        self, message: dict, target: Element, before: Snapshot
    ) -> Snapshot:
        if not self.verify_tap:
            return self._after(message)
        wait = message.get("wait")
        deadline = time.monotonic() + self.action_timeout_s
        if wait:
            deadline = max(deadline, time.monotonic() + self.wait_timeout_s)
        last = before
        identical = 0
        previous = None
        meaningful = False
        while True:
            snapshot = self._capture_raw()
            last = snapshot
            signature = snapshot_signature(snapshot)
            identical = identical + 1 if signature == previous else 1
            previous = signature
            meaningful = meaningful or self._meaningful_tap_change(
                target, before, snapshot
            )
            needed = 3 if len(snapshot.elements) <= 5 else 2
            settled = identical >= needed
            wait_met = wait is None or condition_met(snapshot, dict(wait))
            if meaningful and settled and wait_met:
                if not snapshot.elements:
                    raise AccessibilityUnavailable(snapshot)
                return snapshot
            if time.monotonic() >= deadline:
                if wait is not None and not wait_met:
                    raise WaitTimeout(last)
                if not meaningful:
                    raise ActionUnverified(last)
                raise WaitTimeout(last)
            time.sleep(self.poll_interval_s)

    def _wait_open(self, message: dict, predicate) -> Snapshot:
        wait = message.get("wait")
        deadline = time.monotonic() + self.open_timeout_s
        while True:
            snapshot = self._capture_raw()
            if predicate(snapshot) and (
                wait is None or condition_met(snapshot, dict(wait))
            ):
                return snapshot
            if time.monotonic() >= deadline:
                raise WaitTimeout(snapshot)
            time.sleep(self.poll_interval_s)

    # -- dispatch -----------------------------------------------------
    def handle(self, message: dict) -> dict:
        request_id = message.get("id") if isinstance(message, dict) else None
        try:
            protocol.validate_request(message)
        except protocol.ProtocolError as error:
            return self._error(request_id, "protocol_error", str(error))
        cmd = message["cmd"]
        self._redacted = bool(message.get("redacted"))
        try:
            if cmd == "health":
                return self._health(request_id)
            if "session" in message and message["session"] != self.session:
                fresh = self._capture_raw()
                return self._error(
                    request_id,
                    "stale_ref",
                    "session tidak cocok, daemon sudah restart",
                    fresh,
                )
            snapshot = self._dispatch(cmd, message)
        except ConfirmationRequired as gate:
            return protocol.error(
                request_id,
                "confirmation_required",
                str(gate),
                render(gate.snapshot, redacted=self._redacted),
                session=self.session,
                generation=gate.snapshot.generation,
                action=gate.action,
            )
        except StaleRef as stale:
            return self._error(request_id, "stale_ref", stale.reason, stale.fresh)
        except AmbiguousMatch as ambiguous:
            return self._error(
                request_id, "ambiguous", str(ambiguous), ambiguous.snapshot
            )
        except MacroNotFound as not_found:
            return self._error(
                request_id, not_found.code, str(not_found), not_found.snapshot
            )
        except WaitTimeout as timeout:
            return self._error(request_id, "timeout", str(timeout), timeout.snapshot)
        except ActionUnverified as unverified:
            return self._error(
                request_id,
                "action_unverified",
                str(unverified),
                unverified.snapshot,
            )
        except AccessibilityUnavailable as unavailable:
            return self._error(
                request_id,
                "accessibility_unavailable",
                str(unavailable),
                unavailable.snapshot,
            )
        except ActionError as action_error:
            return self._error(
                request_id,
                action_error.code,
                action_error.message,
                self._capture_raw(),
            )
        except LookupError as error:
            return self._error(
                request_id, "not_found", str(error), self._capture_raw()
            )
        extra = {}
        if cmd == "find":
            extra["matches"] = getattr(self, "_find_matches", [])
        return self._ok(request_id, snapshot, **extra)

    def _health(self, request_id) -> dict:
        root = self.tree_provider()
        root_available = bool(flatten(root))
        return protocol.ok(
            request_id,
            self.store.generation,
            "",
            session=self.session,
            port=self.port,
            bound=True,
            root_available=root_available,
            package=root.package,
        )

    def _dispatch(self, cmd: str, message: dict) -> Snapshot:
        if cmd == "snapshot":
            return self._capture()
        if cmd in protocol.REF_COMMANDS:
            return self._ref_command(cmd, message)
        if cmd == "find":
            snapshot = self._capture()
            matches = query_matches(snapshot.elements, message)
            if not matches:
                raise MacroNotFound("elemen tidak ditemukan", snapshot)
            self._find_matches = [
                {
                    "ref": element.ref,
                    "internal_ref": "@" + element.internal_id,
                    "role": element.node.role,
                    "score": score,
                }
                for score, element in matches[:20]
            ]
            return snapshot
        if cmd == "find_and_tap":
            return self._find_and_tap(message)
        if cmd == "swipe":
            return self._swipe(message)
        if cmd in {"shade", "recents", "quick_settings"}:
            return self._system(message, cmd)
        if cmd == "orientation":
            return self._capture()
        if cmd == "open_url":
            return self._open_url(message)
        if cmd == "scroll_until":
            self._capture()
            snapshot = scroll_until(
                self._capture_raw,
                self.executor,
                str(message["text"]),
                direction=message.get("direction", "down"),
            )
            if message.get("wait"):
                return self._after(message)
            return snapshot
        if cmd == "open_app":
            target = str(message["target"])
            if self.executor.open_app(target) is False:
                raise ActionError("not_found", "aplikasi tidak ditemukan")
            pkg = package_for_target(target)
            return self._wait_open(
                message,
                lambda snap: snap.package == pkg and bool(snap.elements),
            )
        if cmd == "open_search":
            target = str(message["target"])
            text = str(message["text"])
            if self.executor.open_search(target, text) is False:
                raise ActionError("action_failed", "open_search gagal")
            query = normalize(text)
            return self._wait_open(
                message,
                lambda snap: snap.package == "com.android.vending"
                and play_results_context(snap.elements)
                and any(
                    query in normalize(e.label)
                    or query in normalize(e.subtitle)
                    for e in snap.elements
                ),
            )
        if cmd in {"back", "home"}:
            before = self._capture()
            result = self.executor.back() if cmd == "back" else self.executor.home()
            if result is False:
                raise ActionError("action_failed", f"{cmd} gagal")
            return self._verify_change(message, before, cmd)
        if cmd == "wait_for":
            snapshot, met = wait_until(
                self._capture_raw,
                dict(message["wait"]),
                timeout_s=self.wait_timeout_s,
                interval_s=self.poll_interval_s,
            )
            if not met:
                raise WaitTimeout(snapshot)
            if not snapshot.elements:
                raise AccessibilityUnavailable(snapshot)
            return snapshot
        raise ActionError("protocol_error", cmd)  # pragma: no cover

    def _ref_command(self, cmd: str, message: dict) -> Snapshot:
        root = self.tree_provider()
        if not flatten(root):
            raise AccessibilityUnavailable(self.store.capture(root))
        resolved = self.store.resolve(message["ref"], root)
        element = resolved.element
        before = self.store.current
        assert before is not None
        self._gate(message, element, before)
        if cmd == "tap":
            if self.executor.tap(element) is False:
                raise ActionError("action_failed", "tap gagal")
            return self._verify_tap(message, element, before)
        if cmd == "longpress":
            result = self.executor.longpress(element)
        elif cmd == "fill":
            result = self.executor.fill(
                element, str(message["text"]), bool(message.get("submit"))
            )
        else:
            result = self.executor.scroll(
                element, message.get("direction", "down")
            )
        if result is False:
            raise ActionError("action_failed", f"{cmd} gagal")
        if cmd in {"longpress", "scroll"} and self.verify_tap:
            return self._verify_change(message, before, cmd)
        return self._after(message)

    def _gate(self, message: dict, element: Element, snapshot: Snapshot):
        action = detected_action(element)
        if (
            not action
            and message.get("cmd") == "fill"
            and message.get("submit")
            and element.alias == "message-input"
        ):
            action = "send"
        if action and not confirmed(message, action):
            raise ConfirmationRequired(action, snapshot)

    def _verify_change(
        self, message: dict, before: Snapshot, action: str
    ) -> Snapshot:
        if message.get("wait"):
            return self._after(message)
        deadline = time.monotonic() + self.action_timeout_s
        last = before
        identical = 0
        previous = None
        changed = False
        while True:
            snapshot = self._capture_raw()
            last = snapshot
            signature = snapshot_signature(snapshot)
            identical = identical + 1 if signature == previous else 1
            previous = signature
            changed = changed or signature != snapshot_signature(before)
            needed = 3 if len(snapshot.elements) <= 5 else 2
            if changed and identical >= needed:
                if not snapshot.elements:
                    raise AccessibilityUnavailable(snapshot)
                return snapshot
            if time.monotonic() >= deadline:
                if not changed:
                    # Home idempoten: sudah di launcher adalah tujuan
                    # tercapai, bukan aksi tak terverifikasi.
                    if action == "home" and "launcher" in last.package:
                        return last
                    raise ActionUnverified(last)
                return last
            time.sleep(self.poll_interval_s)

    def _swipe(self, message: dict) -> Snapshot:
        before = self._capture()
        element = None
        if message.get("ref"):
            element = self.store.resolve(message["ref"], self.tree_provider()).element
            before = self.store.current or before
        result = self.executor.swipe(element, message.get("direction", "up"))
        if result is False:
            raise ActionError("action_failed", "swipe gagal")
        return self._verify_change(message, before, "swipe")

    def _system(self, message: dict, action: str) -> Snapshot:
        before = self._capture()
        result = self.executor.system(action)
        if result is False:
            raise ActionError("action_failed", f"{action} gagal")
        return self._verify_change(message, before, action)

    def _open_url(self, message: dict) -> Snapshot:
        url = str(message["url"])
        target = str(message.get("target") or "")
        if self.executor.open_url(url, target) is False:
            raise ActionError("action_failed", "open_url gagal")
        host = url.split("://", 1)[-1].split("/", 1)[0].casefold()
        pkg = package_for_target(target) if target else ""

        def arrived(snapshot: Snapshot) -> bool:
            if pkg and snapshot.package != pkg:
                return False
            if not snapshot.elements:
                return False
            return any(
                host in normalize(element.label)
                or host in normalize(element.subtitle)
                for element in snapshot.elements
            ) or bool(pkg)

        return self._wait_open(message, arrived)

    def _find_and_tap(self, message: dict) -> Snapshot:
        text = str(message["text"])
        before = self._capture()
        criteria = {
            key: message[key]
            for key in ("exact", "role", "resource", "action", "package")
            if key in message
        }
        criteria.update({"text": text, "clickable": True})
        matches = query_matches(before.elements, criteria)
        if not matches:
            raise MacroNotFound(f"teks tidak ditemukan: {text!r}", before)
        target = best_unique(matches)
        if target is None:
            raise AmbiguousMatch(
                text, before, [element.ref for _, element in matches]
            )
        self._gate(message, target, before)
        if self.executor.tap(target) is False:
            raise ActionError("action_failed", "tap gagal")
        return self._verify_tap(message, target, before)

"""Protokol JSON-lines agent ke daemon.

Satu request satu baris JSON, satu respons satu baris JSON.
Respons aksi membawa snapshot atau diff; respons stale_ref membawa
snapshot segar pada respons yang sama. Semua respons membawa session
daemon; request boleh membawa session/gen snapshot asalnya.
"""
from __future__ import annotations

import json

COMMANDS = {
    "snapshot",
    "health",
    "open_app",
    "open_search",
    "open_url",
    "find",
    "tap",
    "longpress",
    "fill",
    "scroll",
    "swipe",
    "scroll_until",
    "find_and_tap",
    "back",
    "home",
    "shade",
    "recents",
    "quick_settings",
    "orientation",
    "wait_for",
    # Jalur background: adapter API berizin atau intent lewati-UI,
    # tanpa membuka aplikasi di layar pengguna.
    "bg_status",
    "transport_status",
    "set_alarm",
    "dismiss_alarm",
    "enable_alarm",
    "delete_alarm",
    "update_alarm",
    "snooze_alarm",
    "list_alarms",
    "next_alarm",
    "set_timer",
    "cancel_timer",
    "pause_timer",
    "resume_timer",
    "timer_status",
    "list_timers",
    "list_events",
    "search_events",
    "create_event",
    "update_event",
    "delete_event",
    "list_contacts",
    "search_contacts",
    "create_contact",
    "update_contact",
    "delete_contact",
    "list_sms",
    "read_sms",
    "send_sms",
    "delete_sms",
    "call",
    "list_call_log",
    "delete_call_log",
    "list_notifications",
    "dismiss_notification",
    "notification_action",
    "reply_notification",
    "health_status",
    "read_health",
    "write_health_steps",
}

REF_COMMANDS = {"tap", "longpress", "fill", "scroll"}
DIRECTIONS = {"down", "up", "left", "right"}
WAIT_KEYS = {
    "text", "package", "ref", "screen", "gone",
    "keyboard", "orientation", "lock",
}
QUERY_KEYS = {"text", "exact", "role", "resource", "action", "package", "clickable"}
OPEN_SEARCH_TARGETS = {"playstore", "play store", "com.android.vending"}


class ProtocolError(ValueError):
    pass


def encode(message: dict) -> str:
    return json.dumps(message, ensure_ascii=False, separators=(",", ":"))


def decode(line: str) -> dict:
    try:
        message = json.loads(line)
    except json.JSONDecodeError as error:
        raise ProtocolError(f"JSON tidak valid: {error.msg}") from error
    if not isinstance(message, dict):
        raise ProtocolError("pesan harus objek JSON")
    return message


def _require_text(message: dict, field: str, cmd: str) -> str:
    value = message.get(field)
    if not isinstance(value, str) or not value.strip():
        raise ProtocolError(f"{cmd} butuh {field} non-kosong")
    return value


def validate_wait(wait, cmd: str) -> dict:
    if not isinstance(wait, dict) or not wait:
        raise ProtocolError(f"{cmd} butuh wait berupa object non-kosong")
    unknown = set(wait) - WAIT_KEYS
    if unknown:
        raise ProtocolError(f"kunci wait tidak dikenal: {sorted(unknown)}")
    for key in ("text", "package", "screen", "gone"):
        if key in wait and (
            not isinstance(wait[key], str) or not wait[key].strip()
        ):
            raise ProtocolError(f"wait.{key} harus teks non-kosong")
    if "ref" in wait and (
        not isinstance(wait["ref"], str) or not wait["ref"].startswith("@")
    ):
        raise ProtocolError("wait.ref harus diawali @")
    return wait


def validate_request(message: dict) -> dict:
    if not isinstance(message, dict):
        raise ProtocolError("pesan harus objek JSON")
    cmd = message.get("cmd")
    if cmd not in COMMANDS:
        raise ProtocolError(f"cmd tidak dikenal: {cmd!r}")
    if "session" in message and not isinstance(message["session"], str):
        raise ProtocolError("session harus teks")
    if "gen" in message and (
        not isinstance(message["gen"], int) or isinstance(message["gen"], bool)
    ):
        raise ProtocolError("gen harus bilangan bulat")
    if "redacted" in message and not isinstance(message["redacted"], bool):
        raise ProtocolError("redacted harus boolean")
    if "confirm" in message and not isinstance(message["confirm"], str):
        raise ProtocolError("confirm harus teks nama aksi")
    if cmd in REF_COMMANDS:
        ref = message.get("ref")
        if not isinstance(ref, str) or not ref.startswith("@") or len(ref) < 2:
            raise ProtocolError(f"{cmd} butuh ref diawali @")
    if cmd == "fill":
        if "text" not in message or not isinstance(message["text"], str):
            raise ProtocolError("fill butuh text")
        if "submit" in message and not isinstance(message["submit"], bool):
            raise ProtocolError("submit harus boolean")
    if cmd in {"scroll_until", "find_and_tap"}:
        _require_text(message, "text", cmd)
    if cmd in {"find", "find_and_tap", "scroll_until"}:
        for key in ("role", "resource", "action", "package"):
            if key in message:
                _require_text(message, key, cmd)
        if "exact" in message and not isinstance(message["exact"], bool):
            raise ProtocolError("exact harus boolean")
        if "clickable" in message and not isinstance(message["clickable"], bool):
            raise ProtocolError("clickable harus boolean")
    if cmd == "find" and not any(
        key in message for key in ("text", "role", "resource", "action", "package")
    ):
        raise ProtocolError("find butuh text/role/resource/action/package")
    if cmd == "swipe":
        if message.get("direction", "up") not in DIRECTIONS:
            raise ProtocolError("direction tidak valid")
        if "ref" in message and (
            not isinstance(message["ref"], str)
            or not message["ref"].startswith("@")
        ):
            raise ProtocolError("swipe ref harus diawali @")
    if cmd == "open_url":
        url = _require_text(message, "url", cmd)
        if not url.startswith(("https://", "http://")):
            raise ProtocolError("open_url hanya http/https")
        if "target" in message:
            _require_text(message, "target", cmd)
    if cmd == "open_app":
        _require_text(message, "target", cmd)
    if cmd == "open_search":
        target = _require_text(message, "target", cmd)
        if target.strip().casefold() not in OPEN_SEARCH_TARGETS:
            raise ProtocolError(f"open_search target tidak dikenal: {target!r}")
        _require_text(message, "text", cmd)
    if cmd in {"scroll", "scroll_until"} and message.get(
        "direction", "down"
    ) not in DIRECTIONS:
        raise ProtocolError("direction tidak valid")
    def _int_in(field, low, high):
        value = message.get(field)
        return (
            isinstance(value, int)
            and not isinstance(value, bool)
            and low <= value <= high
        )

    for field in ("limit", "offset", "days_ahead", "days"):
        if field in message and not _int_in(field, 0, 100000):
            raise ProtocolError(
                f"{field} harus bilangan bulat non-negatif"
            )
    if cmd in {"set_alarm", "dismiss_alarm", "enable_alarm",
               "delete_alarm", "update_alarm"}:
        if cmd == "set_alarm":
            if not _int_in("hour", 0, 23):
                raise ProtocolError("set_alarm butuh hour 0-23")
        elif not (
            isinstance(message.get("id"), str) and message["id"].strip()
        ) and not _int_in("hour", 0, 23):
            raise ProtocolError(f"{cmd} butuh id atau hour 0-23")
        if "minute" in message and not _int_in("minute", 0, 59):
            raise ProtocolError(f"{cmd} minute harus 0-59")
        if "new_hour" in message and not _int_in("new_hour", 0, 23):
            raise ProtocolError("update_alarm new_hour harus 0-23")
        if "new_minute" in message and not _int_in("new_minute", 0, 59):
            raise ProtocolError("update_alarm new_minute harus 0-59")
        if "days" in message:
            days = message["days"]
            if not isinstance(days, list) or any(
                not isinstance(d, int) or isinstance(d, bool)
                or not 1 <= d <= 7
                for d in days
            ):
                raise ProtocolError("days harus array hari 1-7")
    if cmd == "snooze_alarm" and "minutes" in message \
            and not _int_in("minutes", 1, 120):
        raise ProtocolError("snooze_alarm minutes harus 1-120")
    if cmd == "set_timer" and not _int_in("seconds", 1, 604800):
        raise ProtocolError("set_timer butuh seconds positif")
    if cmd == "create_event":
        _require_text(message, "title", cmd)
        for field in ("start_ms", "end_ms"):
            if not isinstance(message.get(field), int):
                raise ProtocolError(f"create_event butuh {field}")
    if cmd in {"update_event", "delete_event"} \
            and not isinstance(message.get("event_id"), int):
        raise ProtocolError(f"{cmd} butuh event_id")
    if cmd in {"search_events", "search_contacts"}:
        _require_text(message, "text", cmd)
    if cmd == "create_contact":
        _require_text(message, "name", cmd)
    if cmd in {"update_contact", "delete_contact"} \
            and not isinstance(message.get("contact_id"), int):
        raise ProtocolError(f"{cmd} butuh contact_id")
    if cmd == "read_sms" and not isinstance(message.get("sms_id"), int) \
            and not (isinstance(message.get("text"), str)
                     and message["text"].strip()):
        raise ProtocolError("read_sms butuh sms_id atau text")
    if cmd == "delete_sms" \
            and not isinstance(message.get("sms_id"), int):
        raise ProtocolError("delete_sms butuh sms_id")
    if cmd == "send_sms":
        _require_text(message, "number", cmd)
        if not isinstance(message.get("text"), str):
            raise ProtocolError("send_sms butuh text")
    if cmd == "call":
        _require_text(message, "number", cmd)
    if cmd == "delete_call_log" \
            and not isinstance(message.get("call_id"), int) \
            and message.get("all") is not True:
        raise ProtocolError("delete_call_log butuh call_id atau all=true")
    if cmd in {"dismiss_notification", "reply_notification",
               "notification_action"}:
        _require_text(message, "key", cmd)
    if cmd == "reply_notification":
        _require_text(message, "text", cmd)
    if cmd == "notification_action" \
            and "action_index" not in message \
            and not (isinstance(message.get("action_title"), str)
                     and message["action_title"].strip()):
        raise ProtocolError(
            "notification_action butuh action_index atau action_title"
        )
    if cmd == "read_health" and message.get("type") not in {
        "steps", "heart_rate", "sleep"
    }:
        raise ProtocolError(
            "read_health type harus steps/heart_rate/sleep"
        )
    if cmd == "write_health_steps":
        count = message.get("count")
        if not isinstance(count, int) or isinstance(count, bool) \
                or count <= 0:
            raise ProtocolError("write_health_steps butuh count positif")
    if "wait" in message:
        validate_wait(message["wait"], cmd)
    elif cmd == "wait_for":
        raise ProtocolError("wait_for butuh wait berupa object non-kosong")
    return message


def ok(
    request_id,
    generation: int,
    snapshot_text: str = "",
    session: str = "",
    **extra,
) -> dict:
    return {
        "id": request_id,
        "ok": True,
        "gen": generation,
        "session": session,
        "snapshot": snapshot_text,
        **extra,
    }


def error(
    request_id,
    code: str,
    message: str,
    snapshot_text: str = "",
    session: str = "",
    generation: int | None = None,
    **extra,
) -> dict:
    response = {
        "id": request_id,
        "ok": False,
        "error": code,
        "message": message,
        "session": session,
        "snapshot": snapshot_text,
        **extra,
    }
    if generation is not None:
        response["gen"] = generation
    return response

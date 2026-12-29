"""CLI agent: bicara ke daemon lewat socket, atau mode demo fixture."""
from __future__ import annotations

import argparse
import json
import sys

from .executor import RecordingExecutor
from .fixtures import play_store_tree, whatsapp_tree
from .handler import DaemonHandler
from .transport import InMemoryTransport, SocketTransport


def _demo_transport(app: str) -> InMemoryTransport:
    tree = whatsapp_tree() if app == "whatsapp" else play_store_tree()
    # Fixture statis tidak berubah sesudah tap, jadi verifikasi tap
    # dimatikan khusus demo; daemon asli selalu memverifikasi.
    handler = DaemonHandler(
        lambda: tree,
        RecordingExecutor(),
        wait_timeout_s=0.5,
        open_timeout_s=0.5,
        verify_tap=False,
    )
    return InMemoryTransport(handler.handle)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(prog="sh", description="SnapHarness CLI")
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=49321)
    parser.add_argument("--demo", choices=["whatsapp", "playstore"], help="fixture lokal")
    parser.add_argument("--session", help="session snapshot asal ref")
    parser.add_argument("--gen", type=int, help="gen snapshot asal ref")
    parser.add_argument("--redacted", action="store_true")
    parser.add_argument("--confirm", help="token konfirmasi aksi berdampak")
    sub = parser.add_subparsers(dest="cmd", required=True)
    sub.add_parser("snapshot")
    sub.add_parser("health")
    sub.add_parser("orientation")
    find = sub.add_parser("find")
    find.add_argument("text", nargs="?")
    find.add_argument("--role")
    find.add_argument("--resource")
    find.add_argument("--action")
    find.add_argument("--package")
    find.add_argument("--exact", action="store_true")
    for name in ("tap", "longpress"):
        item = sub.add_parser(name)
        item.add_argument("ref")
    fill = sub.add_parser("fill")
    fill.add_argument("ref")
    fill.add_argument("text")
    fill.add_argument("--submit", action="store_true")
    scroll = sub.add_parser("scroll")
    scroll.add_argument("ref")
    scroll.add_argument("direction", nargs="?", default="down")
    for name in ("scroll_until", "find_and_tap"):
        item = sub.add_parser(name)
        item.add_argument("text")
        item.add_argument("--role")
        item.add_argument("--resource")
        item.add_argument("--action")
        item.add_argument("--package")
        item.add_argument("--exact", action="store_true")
        if name == "scroll_until":
            item.add_argument("--direction", default="down")
    swipe = sub.add_parser("swipe")
    swipe.add_argument("direction", nargs="?", default="up")
    swipe.add_argument("--ref")
    open_app = sub.add_parser("open_app")
    open_app.add_argument("target")
    open_search = sub.add_parser("open_search")
    open_search.add_argument("text")
    open_search.add_argument("--target", default="playstore")
    open_url = sub.add_parser("open_url")
    open_url.add_argument("url")
    open_url.add_argument("--target", default="")
    sub.add_parser("back")
    sub.add_parser("home")
    sub.add_parser("shade")
    sub.add_parser("recents")
    sub.add_parser("quick_settings")
    args = parser.parse_args(argv)

    message: dict = {"cmd": args.cmd}
    for field in (
        "ref", "text", "direction", "target", "role", "resource",
        "action", "package", "url",
    ):
        value = getattr(args, field, None)
        if value:
            message[field] = value
    if getattr(args, "exact", False):
        message["exact"] = True
    if args.redacted:
        message["redacted"] = True
    if args.confirm:
        message["confirm"] = args.confirm
    if getattr(args, "submit", False):
        message["submit"] = True
    if args.session:
        message["session"] = args.session
    if args.gen is not None:
        message["gen"] = args.gen

    transport = (
        _demo_transport(args.demo)
        if args.demo
        else SocketTransport(args.host, args.port)
    )
    try:
        if args.demo and args.cmd not in {"snapshot", "health"}:
            # Ref hanya sah sesudah snapshot; demo satu proses mengambilnya dulu.
            transport.request({"cmd": "snapshot"})
        response = transport.request(message)
    finally:
        close = getattr(transport, "close", None)
        if close:
            close()
    if response.get("snapshot"):
        print(response["snapshot"])
        if not response.get("ok"):
            print(
                f"error: {response.get('error')} {response.get('message', '')}",
                file=sys.stderr,
            )
    else:
        print(json.dumps(response, ensure_ascii=False))
    return 0 if response.get("ok") else 1


if __name__ == "__main__":
    sys.exit(main())

"""Transport baris JSON: socket ke daemon atau in-memory untuk tes."""
from __future__ import annotations

import socket
from typing import Callable

from .protocol import ProtocolError, decode, encode

Handler = Callable[[dict], dict]


class InMemoryTransport:
    def __init__(self, handler: Handler):
        self.handler = handler
        self._next_id = 1

    def request(self, message: dict) -> dict:
        message = dict(message)
        if "id" not in message:
            message["id"] = self._next_id
        self._next_id = max(self._next_id, int(message["id"]) + 1) \
            if isinstance(message["id"], int) else self._next_id + 1
        return decode(encode(self.handler(decode(encode(message)))))


class SocketTransport:
    """Koneksi persisten ke daemon; satu request, satu respons.

    Id request dibuat unik per koneksi dan id respons divalidasi bila
    ada. Koneksi putus hanya dicoba ulang sekali untuk snapshot:
    aksi lain bisa saja sudah jalan di daemon sebelum putus.
    """

    def __init__(self, host: str = "127.0.0.1", port: int = 49321, timeout: float = 10.0):
        self.host = host
        self.port = port
        self.timeout = timeout
        self._next_id = 1
        self._connect()

    def _connect(self) -> None:
        self.sock = socket.create_connection(
            (self.host, self.port), timeout=self.timeout
        )
        self.file = self.sock.makefile("rwb", buffering=0)

    def _round_trip(self, message: dict) -> dict:
        self.file.write((encode(message) + "\n").encode("utf-8"))
        line = self.file.readline()
        if not line:
            raise ConnectionError("daemon menutup koneksi")
        response = decode(line.decode("utf-8"))
        if "id" in response and response["id"] != message["id"]:
            raise ProtocolError(
                f"id respons {response['id']!r} tidak cocok "
                f"dengan request {message['id']!r}"
            )
        return response

    def request(self, message: dict) -> dict:
        message = dict(message)
        message["id"] = self._next_id
        self._next_id += 1
        try:
            return self._round_trip(message)
        except (ConnectionError, OSError):
            if message.get("cmd") != "snapshot":
                raise
            try:
                self.close()
            except OSError:
                pass
            self._connect()
            return self._round_trip(message)

    def close(self) -> None:
        try:
            self.file.close()
        finally:
            self.sock.close()

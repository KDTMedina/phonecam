"""Wire protocol v1 (see docs/PROTOCOL.md). Pure Python, no third-party deps."""

from __future__ import annotations

import struct
from dataclasses import dataclass
from typing import BinaryIO

MAGIC = b"PCAM"
VERSION = 1
MAX_PAYLOAD = 16 * 1024 * 1024

MSG_HELLO = 0x01
MSG_CONFIG = 0x02
MSG_FRAME = 0x03
MSG_BYE = 0x04

CODEC_H264 = 0x01
FLAG_KEYFRAME = 0x01

_HEADER = struct.Struct(">BI")
_HELLO = struct.Struct(">HHBB")
_FRAME_PREFIX = struct.Struct(">QB")


class ProtocolError(Exception):
    """The peer violated the protocol."""


class StreamClosed(Exception):
    """The peer closed the connection."""


@dataclass(frozen=True)
class Hello:
    width: int
    height: int
    fps: int
    codec: int = CODEC_H264


@dataclass(frozen=True)
class Config:
    data: bytes


@dataclass(frozen=True)
class Frame:
    pts_us: int
    key_frame: bool
    data: bytes


@dataclass(frozen=True)
class Bye:
    pass


Message = Hello | Config | Frame | Bye


def _read_exact(stream: BinaryIO, size: int) -> bytes:
    buf = stream.read(size)
    if buf is None or len(buf) != size:
        raise StreamClosed(f"expected {size} bytes, got {0 if buf is None else len(buf)}")
    return buf


def read_preamble(stream: BinaryIO) -> None:
    """Validate the connection preamble."""
    magic = _read_exact(stream, len(MAGIC))
    if magic != MAGIC:
        raise ProtocolError(f"bad magic {magic!r}")
    (version,) = struct.unpack(">B", _read_exact(stream, 1))
    if version != VERSION:
        raise ProtocolError(f"unsupported version {version}")


def read_message(stream: BinaryIO) -> Message | None:
    """Read one message. Returns None for unknown types (already skipped)."""
    msg_type, length = _HEADER.unpack(_read_exact(stream, _HEADER.size))
    if length > MAX_PAYLOAD:
        raise ProtocolError(f"payload too large: {length}")
    payload = _read_exact(stream, length) if length else b""

    if msg_type == MSG_HELLO:
        if len(payload) != _HELLO.size:
            raise ProtocolError("bad HELLO length")
        width, height, fps, codec = _HELLO.unpack(payload)
        return Hello(width, height, fps, codec)
    if msg_type == MSG_CONFIG:
        return Config(payload)
    if msg_type == MSG_FRAME:
        if len(payload) < _FRAME_PREFIX.size:
            raise ProtocolError("bad FRAME length")
        pts_us, flags = _FRAME_PREFIX.unpack_from(payload)
        return Frame(pts_us, bool(flags & FLAG_KEYFRAME), payload[_FRAME_PREFIX.size :])
    if msg_type == MSG_BYE:
        return Bye()
    return None


# Encoders: used by tests and any future Python sender / simulator.


def _frame_message(msg_type: int, payload: bytes) -> bytes:
    return _HEADER.pack(msg_type, len(payload)) + payload


def encode_preamble() -> bytes:
    return MAGIC + bytes([VERSION])


def encode(message: Message) -> bytes:
    if isinstance(message, Hello):
        payload = _HELLO.pack(message.width, message.height, message.fps, message.codec)
        return _frame_message(MSG_HELLO, payload)
    if isinstance(message, Config):
        return _frame_message(MSG_CONFIG, message.data)
    if isinstance(message, Frame):
        flags = FLAG_KEYFRAME if message.key_frame else 0
        payload = _FRAME_PREFIX.pack(message.pts_us, flags) + message.data
        return _frame_message(MSG_FRAME, payload)
    return _frame_message(MSG_BYE, b"")

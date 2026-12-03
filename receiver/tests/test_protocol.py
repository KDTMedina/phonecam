import io
import struct

import pytest

from phonecam_receiver import protocol as p


def _stream(*chunks: bytes) -> io.BytesIO:
    return io.BytesIO(b"".join(chunks))


def test_preamble_ok():
    p.read_preamble(_stream(p.encode_preamble()))


def test_preamble_bad_magic():
    with pytest.raises(p.ProtocolError):
        p.read_preamble(_stream(b"XXXX\x01"))


def test_preamble_bad_version():
    with pytest.raises(p.ProtocolError):
        p.read_preamble(_stream(b"PCAM\x63"))


@pytest.mark.parametrize(
    "message",
    [
        p.Hello(1280, 720, 30),
        p.Config(b"\x00\x00\x00\x01\x67abc\x00\x00\x00\x01\x68de"),
        p.Frame(123_456_789, True, b"\x00\x00\x00\x01\x65payload"),
        p.Frame(2**40, False, b""),
        p.Bye(),
    ],
)
def test_roundtrip(message):
    assert p.read_message(_stream(p.encode(message))) == message


def test_unknown_type_is_skipped():
    unknown = struct.pack(">BI", 0x7F, 3) + b"abc"
    stream = _stream(unknown, p.encode(p.Bye()))
    assert p.read_message(stream) is None
    assert p.read_message(stream) == p.Bye()


def test_truncated_stream():
    data = p.encode(p.Frame(1, True, b"0123456789"))
    with pytest.raises(p.StreamClosed):
        p.read_message(_stream(data[:-3]))


def test_oversized_payload_rejected():
    header = struct.pack(">BI", p.MSG_FRAME, p.MAX_PAYLOAD + 1)
    with pytest.raises(p.ProtocolError):
        p.read_message(_stream(header))


def test_bad_hello_length():
    bad = struct.pack(">BI", p.MSG_HELLO, 2) + b"\x00\x01"
    with pytest.raises(p.ProtocolError):
        p.read_message(_stream(bad))

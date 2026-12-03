"""TCP server: accepts one phone at a time and pumps frames to a sink."""

from __future__ import annotations

import logging
import socket
from collections.abc import Callable

from . import protocol
from .decoder import H264Decoder
from .outputs import FrameSink

log = logging.getLogger(__name__)

SinkFactory = Callable[[int, int, int], FrameSink]


class ReceiverServer:
    def __init__(self, host: str, port: int, sink_factory: SinkFactory) -> None:
        self._host = host
        self._port = port
        self._sink_factory = sink_factory

    def serve_forever(self) -> None:
        with socket.create_server((self._host, self._port)) as server:
            log.info("Listening on %s:%d", self._host, self._port)
            while True:
                conn, addr = server.accept()
                log.info("Phone connected from %s", addr[0])
                with conn:
                    if not self._handle(conn):
                        return
                log.info("Phone disconnected; waiting for a new connection")

    def _handle(self, conn: socket.socket) -> bool:
        """Serve one connection. Returns False when the user asked to quit."""
        conn.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        sink: FrameSink | None = None
        decoder: H264Decoder | None = None
        try:
            with conn.makefile("rb") as stream:
                protocol.read_preamble(stream)
                while True:
                    message = protocol.read_message(stream)
                    if isinstance(message, protocol.Hello):
                        if message.codec != protocol.CODEC_H264:
                            raise protocol.ProtocolError(f"unsupported codec {message.codec}")
                        log.info(
                            "Stream %dx%d @ %d fps", message.width, message.height, message.fps
                        )
                        decoder = H264Decoder()
                        sink = self._sink_factory(message.width, message.height, message.fps)
                    elif isinstance(message, (protocol.Config, protocol.Frame)):
                        if decoder is None or sink is None:
                            raise protocol.ProtocolError("data before HELLO")
                        for rgb in decoder.decode(message.data):
                            if not sink.show(rgb):
                                return False
                    elif isinstance(message, protocol.Bye):
                        return True
        except protocol.StreamClosed:
            return True
        except protocol.ProtocolError as exc:
            log.warning("Protocol error: %s", exc)
            return True
        finally:
            if sink is not None:
                sink.close()

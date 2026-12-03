"""H.264 Annex-B decoding built on PyAV (FFmpeg)."""

from __future__ import annotations

from collections.abc import Iterator
from typing import TYPE_CHECKING

if TYPE_CHECKING:
    import numpy as np


class H264Decoder:
    """Incremental decoder. Feed Annex-B bytes, get RGB frames back."""

    def __init__(self) -> None:
        import av  # imported lazily so protocol tests need no FFmpeg

        self._av = av
        self._ctx = av.CodecContext.create("h264", "r")
        # Ask FFmpeg not to buffer frames for reordering (stream has no B-frames).
        self._ctx.options = {"flags": "low_delay"}

    def decode(self, data: bytes) -> Iterator[np.ndarray]:
        """Yield zero or more HxWx3 uint8 RGB arrays for the given bytes."""
        try:
            packets = self._ctx.parse(data)
            for packet in packets:
                for frame in self._ctx.decode(packet):
                    yield frame.to_ndarray(format="rgb24")
        except self._av.error.FFmpegError:
            # Corrupt or incomplete data (e.g. joined mid-GOP): wait for the next key frame.
            return

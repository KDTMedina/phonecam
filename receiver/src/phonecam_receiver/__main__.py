"""Command line entry point: python -m phonecam_receiver"""

from __future__ import annotations

import argparse
import logging

from .outputs import FrameSink, PreviewSink, VirtualCameraSink
from .server import ReceiverServer


def _build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(prog="phonecam-receiver", description=__doc__)
    parser.add_argument("--host", default="0.0.0.0", help="address to listen on")
    parser.add_argument("--port", type=int, default=5000, help="TCP port (default 5000)")
    parser.add_argument(
        "--output",
        choices=("preview", "virtualcam"),
        default="preview",
        help="preview window, or OBS Virtual Camera",
    )
    return parser


def main() -> None:
    args = _build_parser().parse_args()
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")

    def make_sink(width: int, height: int, fps: int) -> FrameSink:
        if args.output == "virtualcam":
            return VirtualCameraSink(width, height, fps)
        return PreviewSink()

    try:
        ReceiverServer(args.host, args.port, make_sink).serve_forever()
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()

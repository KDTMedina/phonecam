"""Frame sinks: where decoded frames go."""

from __future__ import annotations

from typing import TYPE_CHECKING, Protocol

if TYPE_CHECKING:
    import numpy as np


class FrameSink(Protocol):
    def show(self, frame: np.ndarray) -> bool:
        """Display a frame. Return False to request shutdown."""
        ...

    def close(self) -> None: ...


class PreviewSink:
    """Debug window using OpenCV. Press q or Esc to quit."""

    _TITLE = "PhoneCam preview"

    def __init__(self) -> None:
        import cv2

        self._cv2 = cv2

    def show(self, frame: np.ndarray) -> bool:
        self._cv2.imshow(self._TITLE, self._cv2.cvtColor(frame, self._cv2.COLOR_RGB2BGR))
        return self._cv2.waitKey(1) & 0xFF not in (ord("q"), 27)

    def close(self) -> None:
        self._cv2.destroyAllWindows()


class VirtualCameraSink:
    """Publishes frames to the OBS Virtual Camera (must be installed on Windows)."""

    def __init__(self, width: int, height: int, fps: int) -> None:
        import pyvirtualcam

        self._cam = pyvirtualcam.Camera(width=width, height=height, fps=fps)

    def show(self, frame: np.ndarray) -> bool:
        self._cam.send(frame)
        return True

    def close(self) -> None:
        self._cam.close()

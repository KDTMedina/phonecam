# iOS app (phase 4)

Not implemented yet. Important constraints, since you develop on Windows:

- **Building an iOS app requires Xcode, which only runs on macOS.** Options: a
  Mac (or borrowed one), a cloud Mac (MacStadium, GitHub Actions `macos-*`
  runners for builds), or Xcode on a Mac mini.
- Installing on your own iPhone works with a free Apple ID (app expires after
  7 days) or the paid Apple Developer Program.
- USB mode from Windows needs Apple's USB driver (ships with iTunes /
  Apple Devices) and the usbmuxd protocol; Wi-Fi mode works without it.

## Plan

Same protocol as `docs/PROTOCOL.md`, same pipeline as Android:

1. `AVCaptureSession` with `AVCaptureVideoDataOutput` at 1280x720, 30 fps.
2. `VTCompressionSession` with `kVTProfileLevel_H264_Baseline_AutoLevel`,
   `RealTime = true`, `AllowFrameReordering = false`, data-rate limits (CBR-like),
   max key-frame interval 30 frames.
3. Convert the AVCC output to Annex-B (prefix start codes, extract SPS/PPS from
   the format description) and send CONFIG/FRAME messages.
4. `NWConnection` (Network.framework) TCP with back-pressure dropping.
5. Observe `ProcessInfo.thermalState` and reduce resolution/fps when it rises.

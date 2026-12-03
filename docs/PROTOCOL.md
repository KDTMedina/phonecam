# PhoneCam Wire Protocol — version 1

A phone (sender) opens a TCP connection to the PC (receiver) and streams
H.264 video. All integers are **big-endian**.

The phone always connects *to* the PC. Over Wi-Fi the phone uses the PC's LAN
IP; over USB (Android) `adb reverse tcp:5000 tcp:5000` lets the phone use
`127.0.0.1:5000`. The transport is therefore identical in both cases.

## Connection preamble (sender → receiver, once)

| Bytes | Field   | Value            |
|-------|---------|------------------|
| 4     | magic   | ASCII `PCAM`     |
| 1     | version | `0x01`           |

The receiver closes the connection if the magic or version is wrong.

## Messages (sender → receiver)

Each message is framed as:

| Bytes | Field   | Description                    |
|-------|---------|--------------------------------|
| 1     | type    | message type (below)           |
| 4     | length  | payload length in bytes (u32)  |
| n     | payload | type-specific                  |

Receivers MUST skip unknown message types using `length`.
Maximum payload length is 16 MiB; larger values are a protocol error.

### `0x01` HELLO — first message, once

| Bytes | Field  | Description                |
|-------|--------|----------------------------|
| 2     | width  | pixels (u16)               |
| 2     | height | pixels (u16)               |
| 1     | fps    | nominal frames per second  |
| 1     | codec  | `0x01` = H.264 Annex-B     |

### `0x02` CONFIG — before the first frame

Raw Annex-B bytes containing the SPS and PPS NAL units (start-code prefixed),
exactly as emitted by the encoder's codec-config buffer.

### `0x03` FRAME — one per encoded access unit

| Bytes | Field  | Description                                   |
|-------|--------|-----------------------------------------------|
| 8     | pts_us | presentation timestamp, microseconds (u64)    |
| 1     | flags  | bit 0 = key frame (IDR); other bits reserved  |
| n     | data   | Annex-B H.264 access unit                     |

### `0x04` BYE — optional, empty payload

Graceful end of stream.

## Design rules

- **No B-frames** (Baseline/Constrained-Baseline profile) so decode order equals
  display order and latency stays minimal.
- **Key frame at least every second**, so a receiver can recover quickly after
  loss or after the sender drops frames under back-pressure.
- **The sender never blocks the camera.** When the network cannot keep up the
  sender drops frames until the next key frame instead of queueing them.

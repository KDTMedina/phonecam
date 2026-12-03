# PhoneCam

Use an Android phone (iPhone planned) as a low-latency, low-heat webcam for a
Windows PC, over USB or Wi-Fi.

```
[Phone: Camera2 -> hardware H.264 encoder] --TCP--> [PC: decode -> virtual camera][README.md](README.md)[README.md](README.md)
```

## Layout

| Path | Contents |
|------|----------|
| `android/` | Kotlin app: camera capture, hardware encoding, TCP sender |
| `receiver/` | Python Windows receiver: decode, preview, virtual camera |
| `ios/` | Plan for the Swift app (needs macOS/Xcode) |
| `docs/PROTOCOL.md` | The versioned wire protocol both sides implement |
| `docs/SETUP.md` | Step-by-step setup, from GitHub repo to running webcam |

## Design principles

- **Hardware encode/decode only**; camera frames go straight into the encoder
  surface with no CPU copies or colour conversion.
- **No preview on the phone** in streaming mode, which saves GPU, screen power and heat.
- **Never block the camera**: on back-pressure, drop frames until the next key frame.
- **Protocol first**: both apps are thin implementations of `docs/PROTOCOL.md`.
- **Layered code**: capture, encode, transport and UI are separate components.

Start with [docs/SETUP.md](docs/SETUP.md).

## License

MIT

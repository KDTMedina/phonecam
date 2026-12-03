# Step-by-step: from empty folder to working webcam

## 0. Install the tools (Windows)

| Tool | Why | Install |
|------|-----|---------|
| Git | version control | https://git-scm.com |
| GitHub CLI (`gh`) | create the repo from the terminal | `winget install GitHub.cli` |
| Python 3.10+ | receiver | https://python.org |
| OBS Studio | provides the Windows virtual camera driver (phase 1) | https://obsproject.com |
| Android Studio | build the Android app | https://developer.android.com/studio |
| Android platform-tools (`adb`) | USB mode | bundled with Android Studio |

## 1. Create the GitHub repository

```powershell
cd phonecam                       # the folder from this scaffold
git init -b main
git add .
git commit -m "chore: initial scaffold"
gh auth login                     # once
gh repo create phonecam --private --source=. --remote=origin --push
```

(Or create an empty repo on github.com and run
`git remote add origin <url>` then `git push -u origin main`.)

Recommended settings: protect `main`, require the CI checks, work in feature
branches, use Conventional Commits (`feat:`, `fix:`, `docs:` ...).

## 2. Run the receiver on the PC

```powershell
cd receiver
python -m venv .venv
.venv\Scripts\activate
pip install -e ".[dev,decode,preview,virtualcam]"
pytest                            # protocol tests should pass
python -m phonecam_receiver --output preview
```

Allow Python through Windows Firewall when prompted (Wi-Fi mode only).

## 3. Build and run the Android app

1. Open the `android/` folder in Android Studio.
2. Generate the Gradle wrapper once (if Studio hasn't):
   `gradle wrapper --gradle-version 8.9` inside `android/`.
3. Enable Developer options and USB debugging on the phone, plug it in, press Run.
4. In the app, enter the PC address and press **Start**:
   - **USB:** run `adb reverse tcp:5000 tcp:5000` on the PC, then use `127.0.0.1`.
   - **Wi-Fi:** use the PC's LAN IP (`ipconfig`), phone and PC on the same network
     (5 GHz recommended).

## 4. Use it as a webcam

1. Open OBS once, press **Start Virtual Camera**, then stop it (this registers the driver).
2. Run `python -m phonecam_receiver --output virtualcam`.
3. In Zoom/Teams/Discord choose **OBS Virtual Camera**.

## 5. Roadmap

| Phase | Goal |
|-------|------|
| 1 | Android → Windows over USB/Wi-Fi, OBS virtual camera (this scaffold) |
| 2 | Auto-discovery (mDNS), reconnect, front/back camera, rotation, foreground service |
| 3 | Native Windows virtual camera (Media Foundation Virtual Camera, C++/Rust) replacing OBS |
| 4 | iOS app (Swift, AVFoundation + VideoToolbox), same protocol; see `ios/README.md` |
| 5 | Thermal-aware adaptation, audio (phone mic), packaging/installer |

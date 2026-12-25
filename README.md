# Dragon TV Launcher

Ultra-lightweight pure native Java Android TV launcher designed for minimal RAM consumption, remote-control navigation, and dedicated SmartTube launching on older television hardware.

## Features

- **16:9 widescreen pure-black TV home screen**: Locked to landscape (`sensorLandscape`) with high-contrast static focus rings for 10-foot viewing distance.
- **Left SOURCES sidebar (7 inputs)**: **HDMI 1**, **HDMI 2**, **HDMI 3**, **VGA**, **AV 1**, **AV 2**, **AV 3**. Uses Android TV Input Framework (`TvInputManager` on API 21+), vendor TV source intents, or custom per-port app bindings (long-press OK on any port). Never fakes HDMI switching if the TV firmware blocks direct input control.
- **SmartTube + USB File Manager side by side**: Launch SmartTube directly or browse attached USB flash drives and internal storage (`FileManagerActivity`) to open videos, music, photos, documents, and `.apk` files with your TV remote.
- **Boost RAM & Safe Cleanup**: One-tap **BOOST RAM** stops non-protected optional background apps (`killBackgroundProcesses`) and reports actual free RAM before/after. **CLEANUP** safely categorizes optional user/system apps while protecting Wi-Fi, networking, display, input, settings, SmartTube, and Dragon TV Launcher.
- **Zero bloat**: Pure native Java (`android.*` framework APIs only). Zero AndroidX, zero Jetpack Compose, zero Kotlin runtime, zero background services, zero polling timers, zero WebView, zero analytics, zero ads, and no `INTERNET` permission.
- **Real display mode inspection**: Displays actual hardware output modes (`Display.getSupportedModes()` on API 23+) and read-only system properties on legacy versions. Never fakes resolution changes.
- **One-shot system info strip**: Displays current resolution, Android version/API level, available RAM, and Wi-Fi/Ethernet status read only on resume or manual refresh.

## Critical SmartTube Compatibility Notice

**SmartTube is NOT compatible with Android 4.0 (Ice Cream Sandwich, API 14/15).**

- Official SmartTube (`org.smarttube.stable`, `yuliskov/SmartTube`) requires **Android 4.2 (Jelly Bean MR1, API 17)** or newer.
- Even on Android 4.2–4.4, outdated TLS/SSL certificates and media decoders may cause HTTPS or playback failures.
- Dragon TV Launcher runs cleanly and reports this incompatibility honestly instead of pretending to bypass SmartTube's APK `minSdk`.

See `COMPATIBILITY_REPORT.md` for full technical details.

## Remote Control Key Map

| Remote Key | Action |
|---|---|
| `DPAD_UP` / `DPAD_DOWN` | Move focus between `SMARTTUBE` and secondary controls (`DISPLAY` / `CLEANUP`) |
| `DPAD_LEFT` / `DPAD_RIGHT` | Switch focus between `DISPLAY` and `CLEANUP` |
| `OK` / `ENTER` | Launch SmartTube or activate focused button |
| Long-press `OK` on `SMARTTUBE` | Configure custom SmartTube package ID |
| `MENU` | Open full Dragon TV menu (Display, Cleanup, Package ID, Compatibility Report, Default Launcher Settings, Refresh) |
| `BACK` | Return to launcher from sub-screens; stay on launcher when set as default HOME app |

## Installing the APK

### Option 1: ADB Install
```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Option 2: USB Flash Drive
1. Copy the built `.apk` file to a FAT32 USB flash drive.
2. Enable **Unknown Sources** in TV Settings → Security.
3. Open the APK using a file manager on the TV and tap **Install**.

### Setting as Default Home Launcher
1. Press the **HOME** button on the TV remote.
2. When Android prompts *Complete action using*, choose **Dragon TV Launcher** → **Always** (or open `MENU` → **Default Launcher Settings**).

## Project Structure

```
app/src/main/java/com/example/
  MainActivity.java             Minimalist HOME launcher and remote navigation
  DisplaySettingsActivity.java  Real display mode inspector & verified switcher
  CleanupActivity.java          Safe non-root app cleanup assistant
  SmartTubeManager.java         Package detection, custom override, API 17 check
  TvDisplayManager.java         Hardware Display.Mode & read-only property probe
  SystemInfoManager.java        One-shot resolution, OS, RAM, network snapshot
  CleanupManager.java           App categorization & protected package allowlist
  PlayTriangleView.java         Zero-asset Canvas play badge
```

## Troubleshooting

- **TV says "Parse error" when installing**: Verify your APK build's `minSdk` matches or is lower than the TV's API level, and that the APK is signed with a compatible v1 (JAR) signature for Android 4.0–6.0.
- **SmartTube button says "Not installed"**: Confirm SmartTube is installed, or press `MENU` → **Configure SmartTube Package** and enter its exact package name.
- **Display modes are read-only**: Android 4.0–5.x does not provide a public API for third-party apps to change HDMI output resolution. Use **Open TV Display Settings** or the TV manufacturer's hardware settings menu.
- **Cannot disable a system app**: Non-root launchers cannot silently disable system packages. Use **Open App Info** inside Safe System Cleanup, or re-enable disabled apps from Android Settings → Apps → Disabled (`adb shell pm enable <package_name>`).

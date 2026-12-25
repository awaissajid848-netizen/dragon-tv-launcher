# Dragon TV Launcher — Compatibility Report

## 1. SmartTube & Android 4.0 Compatibility

| Component | Minimum Required Android / API | Status on Android 4.0 (API 14/15) |
|---|---|---|
| **Dragon TV Launcher** | Pure native Java, API 14 design (`android.*` only, zero AndroidX/Compose) | **Source & API compatible** (see toolchain note below) |
| **SmartTube (`org.smarttube.stable`)** | Android 4.2 Jelly Bean MR1 (**API 17+**) | **INCOMPATIBLE** — cannot install or run on Android 4.0 |

### Details
- SmartTube (`yuliskov/SmartTube`) declares `minSdk 17` and depends on APIs introduced after Android 4.0.
- No launcher can bypass the `minSdk` check enforced by Android's `PackageInstaller` or supply missing framework/TLS libraries to an incompatible APK.
- On Android 4.2–4.4, even if an older SmartTube build installs, modern YouTube HTTPS/TLS requirements and hardware video codecs frequently cause failures.
- **Practical alternatives for an Android 4.0 TV**:
  - Connect a low-cost modern HDMI streaming stick (Fire TV Stick, Chromecast with Google TV, Onn Box, Android TV box) running Android 10+.
  - Dragon TV Launcher runs directly on older Android TVs and explicitly reports the OS/SmartTube mismatch inside the launcher UI and Compatibility Report dialog.

## 2. Display Output / Resolution Control

| Android API Level | Capability | Limitation |
|---|---|---|
| **API 14–22 (Android 4.0–5.1)** | Read active resolution, density, refresh rate, and read-only system properties (`ro.sf.lcd_density`, `persist.sys.resolution.aux`, etc.) | **No public API** exists for normal apps to change HDMI/panel resolution. Requires manufacturer TV settings, vendor SDK, or root. |
| **API 23+ (Android 6.0+)** | Enumerate real `Display.getSupportedModes()` and request `WindowManager.LayoutParams.preferredDisplayModeId` for the active window | Only affects the launcher window if firmware honors it; global HDMI resolution still requires TV System Settings, `WRITE_SECURE_SETTINGS`, or root (`wm size WxH` / `wm size reset` on API 18+). |

Dragon TV Launcher **never simulates or fakes** resolution changes and verifies `Display.getMode().getModeId()` after any mode request before displaying a success message.

## 3. System Cleanup & Debloating

- Android strictly prevents non-root, non-device-owner launchers from silently disabling arbitrary system packages.
- Dragon TV Launcher inspects installed apps safely, protects critical OS components (Wi-Fi, networking, package installer, input methods, display services, Settings, SystemUI, SmartTube, and itself), and delegates user-confirmed actions to Android's native `ACTION_DELETE` or `Settings.ACTION_APPLICATION_DETAILS_SETTINGS`.
- Restoration is always available via **Android Settings → Apps → Disabled** or `adb shell pm enable <package_name>`.

## 4. Permissions & Performance Audit

- **Permissions declared**: `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `KILL_BACKGROUND_PROCESSES`, and `READ_EXTERNAL_STORAGE` (`maxSdkVersion="32"` for legacy USB browsing on Android 4.0–12).
- **Permissions omitted**: No `INTERNET`, no `CAMERA`, no `LOCATION`, no `QUERY_ALL_PACKAGES`, no broad Android 13+ media permissions.
- **Runtime overhead**: Zero background `Service`, zero `BroadcastReceiver`, zero `WorkManager`/`AlarmManager`, zero polling timers, zero WebView, zero Room/SQLite, zero Kotlin stdlib, zero AndroidX/Compose.

## 5. Build Toolchain Status (Verified)

- **Build result**: Compiled cleanly with AGP `9.1.1`, `compileSdk 37`, `targetSdk 37`, **`minSdk 14`**, pure Java 8 bytecode (classic Java 7 API usage throughout), locked to `sensorLandscape` 16:9 widescreen orientation.
- **APK output**: `app/build/outputs/apk/debug/app-debug.apk` (41 files total, `classes.dex` = **94 KB** uncompressed, **342 KB** total uncompressed payload, zero Kotlin stdlib, zero AndroidX/Compose).
- **Unit tests**: `./gradlew :app:testDebugUnitTest` — **8/8 passed** (SmartTube API 17 check, package override, display tier classification, mode labels, cleanup protection rules, TV input matching, file manager badge/size formatting, and APK MIME type).
- **TV Input & Background Services note**: Non-root launchers cannot permanently disable OEM OS services or directly switch HDMI/VGA/AV ports on firmware that blocks input APIs; Dragon TV Launcher handles both honestly by providing `Bind TV App` per port, `Open App Info` for disabling optional packages, and safe `BOOST RAM` process clearing.

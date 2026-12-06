# FYT Dual Launcher

**DualPane / DualDash** is a landscape Android launcher built for an FYT 7870 dual-screen head unit in a Porsche Panamera S e-Hybrid. It combines two hosted app windows with the MyPorsche vehicle dashboard in a single APK.

This is an independent, experimental project, not an official Porsche, FYT, SYU, or Google product. Compatibility is firmware-specific; it is not a universal Android split-screen launcher.

## Download

Get the signed APK from [GitHub Releases](https://github.com/htoomyintnaung/fyt-dual-launcher/releases/latest) or the [DualDash website](https://dualdash.technomation.asia/).

Current release: **0.56** · Android **13 / API 33 or newer** · Package **com.syu.launcher.dualpane**.

The GitHub 0.56 APK is the same verified file published through the existing DualDash update feed. GitHub is an additional download location; the app still checks `https://dualdash.technomation.asia/updates/stable.json` for updates.

## Features

- Two hosted app panes for navigation and music/video, with YouTube as the default music-pane app.
- Adjustable pane sizing and per-pane display density.
- Right-side navigation rail, paged app drawer, app selection, and pinned favorites.
- Black dashboard-style interface with weather/location, media title, date/time, connectivity, and hybrid-battery percentage.
- MyPorsche on a physical secondary display or in a compact third column. When the third column is visible, all three columns have equal width.
- Vehicle charge, electric/total range, speed, ambient temperature, trip data, supported car settings, and provisional energy-flow animations.
- Camera integration, configurable turn-signal camera behavior (off by default), and Camera2 diagnostics.
- CAN/firmware callback logging and launcher health diagnostics.
- Verified update downloads, with installation handed to Android's package installer while parked.

### New in 0.56

- **Media Share** replaces the Settings rail button and sends the visible YouTube pane to a compatible HConnect app for sharing.
- Long-press **Apps** to open local launcher settings; tap it to open the app drawer.
- Updated connection hints and accessibility actions to match the new shortcuts.

Actual capture/streaming is handled by HConnect and requires head-unit testing. The launcher does not bypass its setup or consent prompts.

### Hybrid battery status (added in 0.55)

A battery icon and percentage appear beside connectivity. Green means inferred charging, amber inferred discharging, and gray idle or unknown flow. Missing data displays an em dash. This is the **vehicle's hybrid battery**, not the Android device battery. Flow comes from the same decoder signals as MyPorsche; it is not an independently measured battery-current reading.

## Installation and setup

1. Back up existing settings and diagnostic logs, then install the signed APK while parked.
2. Select the launcher as Home using the options available in your firmware.
3. Long-press **Apps** to open local launcher settings. A normal tap opens the app drawer. Android settings remain available inside local settings.
4. Use the shell-access / **Connect windows** setup to authorize the on-device helper. Two real hosted app windows need privileged task/display access; installing the APK alone does not grant that access. The built-in connection depends on the head unit's ADB configuration and authorization. No Shizuku companion is required.
5. Long-press **Navigation** or **Music** to choose an app. A tap adjusts pane emphasis or restores a released pane; a double tap opens the selected app outside the pane.
   With DualPane 0.57 and a compatible HConnect receiver installed on the head unit, an incoming **Cast Device → Audio + Video** session automatically opens over the visible YouTube pane. Back returns to YouTube. The other pane keeps its current app. If the YouTube pane is unavailable, HConnect uses its ordinary cast invitation.
6. Tap **MyPorsche** to show/hide it. Long-press to switch between the primary compact column and secondary display.
7. Tap **Media Share** (the cast-screen icon replacing Settings) to share the visible YouTube pane through HConnect. A compatible HConnect app must be installed. Sharing currently supports the hosted YouTube app, not arbitrary music apps; follow HConnect's consent/setup prompts.

Configure permissions only as needed. Weather needs location access; active media titles need notification access; file logging, camera diagnostics, and APK installation have their own Android permission requirements.

Published builds before **0.39** used a different signing identity and must be uninstalled before installing current releases. Back up first; uninstalling removes app data and requires setup/authorization again. Later official builds use the same release identity. A locally signed build cannot update over an official APK unless it has the same signing key.

## Compatibility and safety

- Developed for one FYT 7870/Panamera setup. Other head units, CAN decoders, car profiles, screen configurations, and firmware revisions may behave differently.
- Vehicle controls use an explicit profile allowlist. Missing or unsupported values remain unknown; the app cannot provide signals the CAN decoder does not expose.
- Tire pressures are hidden until valid values are received. OEM TPMS availability is not guaranteed.
- Camera2 entries do not guarantee usable or concurrently accessible streams. Vendor camera ownership and fixed-size rendering remain hardware-dependent.
- Task preservation reduces interruptions during pane/display changes, but cannot guarantee uninterrupted playback or navigation if Android or the hosted app restarts.
- Do not configure the launcher or install updates while driving. Do not rely on experimental camera or vehicle-state displays as your sole source of driving information.
- Use lawful media playback and follow local restrictions on screens visible to the driver.

## Build from source

Requirements:

- JDK **11**
- Android SDK platform **33**
- Android build-tools **35.0.0**
- Bash and `zip`
- Your own Android APK signing keystore

The standalone build uses `aapt2`, `javac`, `d8`, `zipalign`, and `apksigner`; it does not require Gradle or downloading Java dependencies.

```sh
export ANDROID_HOME=/path/to/Android/sdk
export JAVA_HOME=/path/to/jdk-11
export SIGNING_KEYSTORE=/private/path/to/your-key.jks
export SIGNING_KEY_ALIAS=your-key-alias
read -rs -p 'Keystore password: ' SIGNING_STORE_PASSWORD
export SIGNING_STORE_PASSWORD
# If the key password differs, also export SIGNING_KEY_PASSWORD.
bash build.sh
```

The build runs the pure-Java test suite before creating `dist/DualPane-<version>.apk`. Version values come from `version.properties`. Signing passwords are passed through environment variables, not command-line arguments. No key is generated automatically. Never commit your keystore or passwords.

Custom builds retain the official update-feed URL but are signed with your own identity; the updater rejects official APKs with a different signing certificate. Maintainers of forks should configure their own update policy and distribution identity before publishing builds.

## Source layout and verification

- `app/src/main/java/com/syu/launcher/dualpane`: launcher, app hosting, status bar, cameras, and updater.
- `app/src/main/java/dev/vehicledashboard`: merged MyPorsche UI, vehicle model, and CAN connection.
- `tests`: unit tests and emulator instrumentation fixtures. Some integration tests require a prepared emulator and shell/display fixtures; they are not run by the basic build.
- `TESTING-0.56.txt`: release-specific checks and limitations.
- `research/firmware-rail-icons.json`: vendor-icon provenance, not a firmware dump.

Version 0.56 passed the build/unit suite and emulator checks at 1920×720 and 1280×480, including rail gestures, accessibility, HConnect intent bounds, and status-bar/battery behavior. HConnect requests were intercepted for testing; this does not replace real capture/streaming verification on the head unit.

Firmware APKs, decompiled vendor source trees, private deployment scripts, server access details, signing keys, build output, and runtime logs are excluded from this repository. Releases contain the installable APK separately.

## Privacy and third-party materials

Weather, when enabled, sends approximate coordinates to Open-Meteo and uses Android's location-name provider. Media access reads active media-session metadata. Update checks contact the DualDash server. CAN captures and health logs can contain device/vehicle details: review and redact them before sharing publicly.

Media Share passes the visible YouTube pane's screen coordinates to HConnect when tapped. Any subsequent screen capture or streaming is managed by HConnect and its permissions.

Weather data is provided by [Open-Meteo](https://open-meteo.com/) under CC BY 4.0. See [third-party notices](THIRD_PARTY_NOTICES.md) for firmware-derived icons, artwork, and trademarks. No blanket open-source license has been assigned to this repository; public availability does not relicense third-party materials.

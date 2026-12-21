# Wi-Fi Link

Wi-Fi Link is a small, private Android app for joining Wi-Fi networks by scanning a QR code or by
typing the details yourself. It uses Android's **Wi-Fi network suggestion** API
(`WifiNetworkSuggestion`), so the networks it adds are owned by the app, are removed automatically
when the app is uninstalled, and never touch networks saved by you or other apps. Nothing is forced:
Android decides when to connect.

No internet permission. No ads, analytics, trackers or Google Play services.

## Features

- **QR scanner** - CameraX preview with ZXing decoding fully on-device. A 260dp corner-bracket frame
  with a thin animated scan line, flashlight toggle, short vibration on success, and clear
  permission / error panels. Only the area inside the on-screen frame is decoded, so a QR code
  lying outside the frame is ignored.
- **Manual entry** - network name, security (WPA/WPA2, WPA3, Open), password with a show/hide eye
  icon, hidden-network option and inline validation.
- **Wi-Fi QR parsing** - WPA/WPA2, WPA3 (SAE), open and hidden networks; escaped characters
  (`\;`, `\\`, `\,`, `\:`, `\"`), quoted values, and older payloads without a `T:` field. WEP and
  Enterprise (EAP) codes are rejected with a clear message.
- **Saved networks list** - a password-free notebook of networks added by this app (name, security,
  hidden flag, date). Remove one network or clear all of them; the matching Android suggestions are
  removed through the same API.
- **Instant light / dark switch** - custom theme attributes and in-place re-inflation
  (`setTheme()` + re-inflate), with no `recreate()`, no black flash and no delay. Light greenish day
  palette, navy blue night palette; the icon shows the theme a tap will switch to. Each mode uses a
  fixed Material3 Light/Dark base, so the system dark-mode setting cannot bleed into the chosen
  palette.
- **Hero card** - soft glow and a faint QR motif behind the title, one primary Scan action and one
  outlined manual action.
- **Adaptive launcher icon** with light/dark and monochrome layers.

## Screens

- **Home** - hero card, status card, and a `RecyclerView` (with `DiffUtil`) of networks added by
  this app.
- **Manual entry** - the form described above. Handles keyboard insets on Android 15 edge-to-edge.
- **Scanner** - full-screen CameraX preview, header pill ("Point the camera at a Wi-Fi QR code"),
  centre frame, torch button, and a Cancel button at the bottom.
- Confirmation and replace dialogs survive rotation: a `ViewModel` holds only the pending network
  details in memory.

## Privacy and permissions

| Permission | Why it is needed |
|---|---|
| `CAMERA` | Read QR codes. Optional - manual entry works without it. |
| `VIBRATE` | Short two-pulse confirmation after a successful scan. |
| `CHANGE_WIFI_STATE` | Add and remove this app's own Wi-Fi suggestions. |
| `ACCESS_WIFI_STATE` | Check whether Wi-Fi is on and whether WPA3 is supported. |

There is **no `INTERNET` permission**.

- Passwords stay in memory and in the input fields, and are passed to Android's Wi-Fi service when
  you add a network. They are never written to SharedPreferences, files, logs or backups.
- The saved list stores only SSID, security type, hidden flag and the time it was added.
- Autofill is disabled on the manual-entry fields, so passwords are not offered to system autofill
  storage.
- `allowBackup="false"`, `fullBackupContent="false"` and `dataExtractionRules` exclude everything
  from cloud backups and device-to-device transfers.
- There is no QR generator or encoder anywhere in the app.

## How it works

1. A Wi-Fi QR payload looks like `WIFI:T:WPA;S:name;P:pass;H:true;;`. `QrInspector` splits the
   fields, resolves backslash escapes and validates the SSID (max 32 UTF-8 bytes) and password.
2. `WifiConnector` builds a `WifiNetworkSuggestion` and calls `addNetworkSuggestions()`. If the app
   already suggested the same network, it can replace its own suggestion with the new password.
3. Android 11+ cannot list an app's own suggestions, so `NetworkBook` keeps a password-free
   notebook of what was added. Removing an entry calls `removeNetworkSuggestions()` with a
   placeholder passphrase; clearing all calls it with an empty list, which removes only this app's
   suggestions.
4. `ScanActivity` decodes frames on a single background thread. `ScanGeometry` maps the on-screen
   scan frame onto the camera image (accounting for preview scaling and sensor rotation) and only
   that crop is decoded, so codes outside the frame are ignored. The first valid `WIFI:` payload is
   returned to `MainActivity`, which validates it and asks for confirmation.

## Requirements

- Android 10 (API 29) or newer
- JDK 17
- Android SDK Platform 35 and Build-Tools 35.0.0

## Build

```bash
./gradlew assembleDebug        # debug APK
./gradlew assembleRelease      # minified release APK (R8 + resource shrinking)
./gradlew testReleaseUnitTest  # JVM unit tests
./gradlew lintRelease          # Android lint report
```

On Windows use `gradlew.bat`. The release APK is written to
`app/build/outputs/apk/release/app-release.apk`.

### Release signing

Without extra setup, release builds are signed with the local debug key, so a personal sideload
build installs and updates without any keystore. To sign with your own key, create a
`keystore.properties` file in the project root (it is git-ignored):

```properties
storeFile=/absolute/path/to/release.jks
storePassword=your-store-password
keyAlias=your-key-alias
keyPassword=your-key-password
```

For CI, add the same values as repository secrets: `KEYSTORE_BASE64` (base64 of the `.jks` file),
`KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. If the secrets are not set, the workflow
builds a debug-signed release APK instead.

## GitHub Actions and releases

`.github/workflows/build.yml` runs lint, unit tests and the release build on every push and pull
request to `main` / `master`, and uploads the APK as a build artifact. Pushing a version tag also
creates a GitHub Release with the APK attached:

```bash
git tag v1.0.0
git push origin v1.0.0
```

## Project structure

```text
app/src/main/java/com/wifilink/app/
  LinkApp.kt              Application class
  MainActivity.kt         home: hero, saved list, theme switch, dialogs
  ManualActivity.kt       manual entry form
  ScanActivity.kt         CameraX QR scanner
  SavedAdapter.kt         RecyclerView adapter with DiffUtil
  net/
    NetworkSpec.kt        NetworkSpec, SavedNetwork, Protection
    QrInspector.kt        Wi-Fi QR payload parser (pure Kotlin)
    WifiConnector.kt      Wi-Fi suggestion add / replace / remove
    NetworkBook.kt        password-free SharedPreferences notebook
  ui/
    Appearance.kt         light / dark preference
    QrDecoder.kt          ZXing decode wrapper
    ScanGeometry.kt       maps the on-screen scan frame to a crop of the camera image
    WindowPadding.kt      system bar, cutout and IME insets helper
    Words.kt              result-to-string mapping
app/src/test/java/com/wifilink/app/
  net/QrInspectorTest.kt  Wi-Fi QR payload parsing tests
  ui/ScanGeometryTest.kt  scan frame to camera crop mapping tests
```

## Limitations

- WEP and Enterprise (EAP) networks are not supported; Android's suggestion API does not accept them.
- The app never forces a connection; Android chooses when to join suggested networks.
- QR generation is intentionally not included.
- Scanning needs a back-facing camera; manual entry works without camera permission.

## Credits

Wi-Fi Link is an original, self-contained project: its code, UI, launcher icon and drawables were
written for this app. It is built with open-source libraries - AndroidX, Material Components for
Android, CameraX and ZXing (all under the Apache License 2.0).

## License

MIT - see [LICENSE](LICENSE). You are free to use, modify and share this app, including for
commercial purposes, as long as the copyright notice and license text are kept.

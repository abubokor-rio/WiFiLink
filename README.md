 <div align="center">

# 📶 Wi-Fi Link

**A private, lightweight Android app to join Wi-Fi networks using QR scanning or manual entry**

![Android](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-1.9-7F52FF?logo=kotlin&logoColor=white)
![CameraX](https://img.shields.io/badge/CameraX-1.3.4-4285F4?logo=android&logoColor=white)
![Privacy](https://img.shields.io/badge/Privacy-Offline-16A34A)
![License](https://img.shields.io/badge/License-MIT-blue)

</div>

<p align="center">
  <img src="https://raw.githubusercontent.com/abubokor-rio/WiFiLink/main/screenshots/Dark-1.jpg" width="24%">
  <img src="https://raw.githubusercontent.com/abubokor-rio/WiFiLink/main/screenshots/Dark-2.jpg" width="24%">
  <img src="https://raw.githubusercontent.com/abubokor-rio/WiFiLink/main/screenshots/Day-1.jpg" width="24%">
  <img src="https://raw.githubusercontent.com/abubokor-rio/WiFiLink/main/screenshots/Day-2.jpg" width="24%">
</p>

<div align="center">

**[Download the latest APK](https://github.com/abubokor-rio/WiFiLink/releases/latest)**

</div>

Wi-Fi Link is a small, private Android app for joining Wi-Fi networks by scanning a QR code or entering the details manually.

It uses Android's native **Wi-Fi network suggestion** API (`WifiNetworkSuggestion`). Networks added through the app belong to the app, are automatically removed when it is uninstalled, and never modify networks saved by you or other apps.

Nothing is forced. Android decides when and whether to connect.

No internet permission, ads, analytics, trackers or Google Play services.

## ✨ Features

- **QR Scanner** with CameraX preview and ZXing decoding, fully on-device.
- **Smart scanning frame** with a 260dp corner-bracket frame and animated scan line. Only QR codes inside the frame are decoded.
- Flashlight toggle, short two-pulse vibration on successful scanning and clear permission/error panels.
- **Manual Wi-Fi entry** with network name, security type, password visibility toggle and hidden-network option.
- Supports WPA/WPA2, WPA3 (SAE), open networks and hidden SSIDs.
- Handles escaped characters (`\;`, `\\`, `\,`, `\:` and `\"`), quoted values and older QR payloads without a `T:` field.
- Rejects unsupported WEP and Enterprise (EAP) QR codes with clear messages.
- **Saved networks list** with network name, security type, hidden flag and date added. Passwords are never stored.
- Remove individual networks or use **Remove all** to remove this app's Wi-Fi suggestions.
- **Instant light/dark theme switch** without activity recreation, black flash or noticeable delay.
- Custom light greenish daytime and navy blue nighttime palettes.
- Hero card with soft glow and a faint QR motif, primary Scan action and outlined manual-entry action.
- Adaptive launcher icon with light, dark and monochrome layers.
- No ads, analytics, trackers, internet permission or Google Play services.

## 📱 Screens

- **Home:** Hero card, status card and saved networks list using `RecyclerView` with `DiffUtil`.
- **Manual Entry:** Network configuration form with inline validation and password visibility control.
- **Scanner:** Full-screen CameraX preview, header pill, centre scanning frame, flashlight and Cancel button.
- **Confirmation:** Confirmation and replacement dialogs that survive screen rotation using a `ViewModel`.

## 📷 QR Scanner

- CameraX provides the live camera preview.
- ZXing decodes QR codes locally without uploading camera frames.
- A 260dp corner-bracket frame defines the scanning area.
- An animated scan line indicates the scanning region.
- QR codes outside the frame are ignored.
- A short two-pulse vibration confirms a successful scan.
- Camera permission and scanning errors are displayed through clear UI panels.

## ✍️ Manual Entry

Networks can also be added without scanning a QR code.

Available options:

- Network name (SSID).
- Security type: WPA/WPA2, WPA3 or Open.
- Password with show/hide toggle.
- Hidden-network checkbox.
- Inline validation before submission.

Manual entry works without camera permission.

## 🔐 Supported Wi-Fi networks

| Security type | Support |
|---|---|
| WPA / WPA2 | ✅ |
| WPA3 (SAE) | ✅ |
| Open networks | ✅ |
| Hidden SSIDs | ✅ |
| Older QR payloads without `T:` | ✅ |
| WEP | ❌ |
| Enterprise (EAP / 802.1X) | ❌ |

## ⚙️ How it works

Wi-Fi Link uses Android's native `WifiNetworkSuggestion` API.

1. **QR parsing:** `QrInspector` reads the Wi-Fi QR payload, resolves backslash escapes and validates the SSID (maximum 32 UTF-8 bytes) and password.
2. **Adding networks:** `WifiConnector` creates a `WifiNetworkSuggestion` and submits it through `addNetworkSuggestions()`.
3. **Saving network details:** Android 11+ cannot list an app's own suggestions, so `NetworkBook` maintains a local password-free record of added networks.
4. **Removing networks:** Removing an entry calls `removeNetworkSuggestions()` for that network. Remove all clears only this app's suggestions.
5. **Scanning:** `ScanActivity` decodes camera frames on a single background thread. `ScanGeometry` maps the visible scanning frame to the corresponding camera-image crop, accounting for preview scaling and sensor rotation.

Adding a suggestion does **not** force a connection. Android decides when and whether to connect.

Adding the same network again can replace the app's previous suggestion with the updated password.

All suggestions belong to Wi-Fi Link and Android automatically removes them when the app is uninstalled.

The app never uses the legacy `WifiConfiguration` API or modifies networks saved by you or other apps.

## 🎨 Themes

- Light and dark modes with custom theme attributes.
- Light theme uses a greenish daytime palette.
- Dark theme uses a navy blue palette.
- Instant switching using `setTheme()` and in-place re-inflation.
- No `recreate()`, black flash or noticeable switching delay.
- Each mode uses a fixed Material3 Light/Dark base, preventing system dark-mode settings from affecting the selected palette.
- The theme icon shows the mode that will be activated when tapped.

## 🔒 Privacy and permissions

Wi-Fi Link is designed to work entirely offline.

- **No `INTERNET` permission:** The app cannot establish network connections.
- No ads, analytics, trackers or remote services.
- No Google Play services.
- QR decoding happens locally on the device.
- Camera frames are never stored or transmitted.
- Passwords are never written to SharedPreferences, files, logs or backups.
- Autofill is disabled on manual-entry fields.
- No QR generator or encoder is included.

### Permissions

| Permission | Purpose |
|---|---|
| `CAMERA` | Read Wi-Fi QR codes (optional) |
| `VIBRATE` | Two-pulse confirmation after scanning |
| `CHANGE_WIFI_STATE` | Add and remove this app's Wi-Fi suggestions |
| `ACCESS_WIFI_STATE` | Check Wi-Fi status and WPA3 support |

### Stored data

The saved network list contains only:

- SSID
- Security type
- Hidden-network flag
- Date and time added

Passwords remain in memory and input fields, and are passed to Android's Wi-Fi service when adding a network.

App data is excluded from backups and device-to-device transfers using:

- `allowBackup="false"`
- `fullBackupContent="false"`
- `dataExtractionRules`

## 📱 Requirements

- Android 10 (API 29) or newer.
- JDK 17.
- Android SDK Platform 35.
- Android Build-Tools 35.0.0.

## 🛠️ Build

Using the included Gradle wrapper:

```bash
# Build debug APK
./gradlew assembleDebug

# Build release APK (R8 + resource shrinking)
./gradlew assembleRelease

# Run JVM unit tests
./gradlew testReleaseUnitTest

# Run Android lint
./gradlew lintRelease
```

On Windows, use `gradlew.bat` instead of `./gradlew`.

Release APK location:

```text
app/build/outputs/apk/release/app-release.apk
```

### Release signing

Without extra configuration, release builds are signed with the local debug key. This allows personal sideload builds to install and update without creating a separate keystore.

To use your own signing key, create a `keystore.properties` file in the project root:

```properties
storeFile=/absolute/path/to/release.jks
storePassword=your-store-password
keyAlias=your-key-alias
keyPassword=your-key-password
```

This file is excluded by `.gitignore`.

### GitHub Actions signing

For CI, add these repository secrets under **Settings → Secrets and variables → Actions**:

| Secret | Value |
|---|---|
| `KEYSTORE_BASE64` | Base64-encoded `.jks` file |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Key alias |
| `KEY_PASSWORD` | Key password |

If signing secrets are not configured, the workflow builds a debug-signed release APK instead.

## 🚀 GitHub Actions and releases

`.github/workflows/build.yml` automatically runs:

- Android lint.
- JVM unit tests.
- Release APK build.
- APK artifact upload.

The workflow runs on every push and pull request to `main` / `master`.

Pushing a version tag also creates a GitHub Release with the APK attached:

```bash
git tag v1.0.0
git push origin v1.0.0
```

## 📁 Project structure

```text
app/src/main/java/com/wifilink/app/
├── LinkApp.kt              # Application class
├── MainActivity.kt         # Home, saved list, theme switch and dialogs
├── ManualActivity.kt       # Manual Wi-Fi entry form
├── ScanActivity.kt         # CameraX QR scanner
├── SavedAdapter.kt         # RecyclerView adapter with DiffUtil
├── net/
│   ├── NetworkSpec.kt      # NetworkSpec, SavedNetwork, Protection
│   ├── QrInspector.kt      # Wi-Fi QR payload parser
│   ├── WifiConnector.kt    # Wi-Fi suggestion add / replace / remove
│   └── NetworkBook.kt      # Password-free SharedPreferences notebook
└── ui/
    ├── Appearance.kt       # Light / dark preference
    ├── QrDecoder.kt        # ZXing decode wrapper
    ├── ScanGeometry.kt     # Camera crop and scan-frame mapping
    ├── WindowPadding.kt    # System bar, cutout and IME insets
    └── Words.kt            # Result-to-string mapping

app/src/test/java/com/wifilink/app/
├── net/QrInspectorTest.kt
└── ui/ScanGeometryTest.kt
```

## ⚠️ Limitations

- WEP and Enterprise (EAP / 802.1X) networks are not supported.
- The app never forces a connection. Android controls when to join suggested networks.
- QR code generation is intentionally not included.
- Scanning requires a back-facing camera.
- Manual entry works without camera permission.
- Android may require user approval before using this app's Wi-Fi suggestions.

## 🙏 Credits

Wi-Fi Link is an original, self-contained project. Its code, UI, launcher icon and drawables were written specifically for this app.

Built using open-source libraries:

- AndroidX
- Material Components for Android
- CameraX
- ZXing

These libraries are distributed under the Apache License 2.0.

## 📄 License

MIT License. See [LICENSE](LICENSE).

You are free to use, modify and distribute this app, including for commercial purposes, provided that the copyright notice and license text are retained.

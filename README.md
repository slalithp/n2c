# N2C Electronics — Android App

A dedicated Android application that simplifies connecting to and interacting with N2C Electronics devices.

## Overview

N2C devices expose a web-based interface over their own Wi-Fi Access Point (AP). This app automates the entire connection workflow so users never need to manually manage Wi-Fi settings or type IP addresses.

## User Flow

```
App Launch → Splash Screen
    ↓
Permission Request (Location / Nearby Wi-Fi Devices)
    ↓
Device List  ←──────────────────────────────────┐
    ↓  (scan for N2C- networks)                 │
Select Device                                    │
    ↓  (enter password if secured)              │
Connect to Device AP                             │
    ↓                                            │
Embedded WebView → http://192.168.4.1/           │
    ↓  (Disconnect button)                       │
    └────────────────────────────────────────────┘
```

## Features

- **Splash screen** with N2C Electronics branding
- **Permission handling** for all required Android runtime permissions
- **Wi-Fi scanning** filtered to `N2C-` prefixed SSIDs only
- **Signal strength display** with colour-coded indicators
- **Password dialog** for secured networks with show/hide toggle
- **Programmatic Wi-Fi connection** with API-level branching (API 26–28 / 29+)
- **Embedded WebView** auto-navigating to `192.168.4.1`
- **Self-signed SSL certificate** acceptance for device APs
- **Log file downloads** routed to `Downloads/N2C/` via `DownloadManager`
- **Disconnect & rescan** button from the WebView toolbar
- **Network binding** (`bindProcessToNetwork`) so WebView can reach the device even without internet

## Tech Stack

| Layer | Technology |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose + Material 3 |
| Architecture | MVVM (ViewModel + StateFlow) |
| Navigation | Navigation Compose |
| Wi-Fi (API 26–28) | `WifiManager` + `WifiConfiguration` |
| Wi-Fi (API 29+) | `WifiNetworkSpecifier` + `ConnectivityManager.NetworkCallback` |
| Permissions | Accompanist Permissions |
| Downloads | Android `DownloadManager` |

## Minimum Requirements

- Android 8.0 (API 26) or higher
- Wi-Fi hardware

## Build

1. Open the project in Android Studio Hedgehog or later
2. Ensure `local.properties` contains your SDK path (`sdk.dir=...`)
3. Run `./gradlew assembleDebug` or press **Run** in Android Studio

## Project Structure

```
app/src/main/java/com/n2c/electronics/
├── MainActivity.kt
├── N2CApplication.kt
├── data/
│   ├── WifiNetwork.kt          # Data model
│   └── AppState.kt             # Sealed state classes
├── wifi/
│   └── N2CWifiManager.kt       # Core Wi-Fi service
├── viewmodel/
│   └── WifiViewModel.kt        # UI state management
├── navigation/
│   └── AppNavigation.kt        # Nav graph
└── ui/
    ├── theme/                  # Color, Type, Theme
    ├── screens/
    │   ├── SplashScreen.kt
    │   ├── PermissionScreen.kt
    │   ├── DeviceListScreen.kt
    │   └── WebViewScreen.kt
    └── components/
        ├── DeviceCard.kt
        └── PasswordDialog.kt
```

## Android API Compatibility

| API Level | Wi-Fi Connection Method |
|---|---|
| 26–28 | `WifiManager.addNetwork()` + `enableNetwork()` |
| 29+ | `WifiNetworkSpecifier` + `NetworkRequest` via `ConnectivityManager` |
| 33+ | Additional `NEARBY_WIFI_DEVICES` permission required |

## Known Limitations

- On Android 10+, connecting to an AP without internet causes the OS to prefer a data-connected network. The app uses `bindProcessToNetwork()` to force the WebView to use the device AP network.
- On Android 10+, programmatic Wi-Fi enable is blocked; the app redirects to system Wi-Fi settings.
- iOS support is planned for v2.

## Future Scope (v2)

- Dynamic HMI screens from XML data streams
- XML command interface to send commands to device
- Multi-model device support
- iOS app (Swift/SwiftUI)

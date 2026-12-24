# Miax_so

Miax_so is an Android file-sharing app with offline mini-games.

## Android compatibility
- Minimum Android version: Android 6.0 (API 23).
- Pure Kotlin/JVM application code, with no ABI-specific native libraries; intended to install on ARM32 and ARM64 Android devices.
- Build targets Android API 35.

## Current implemented features
- Nearby-device discovery on the same Wi-Fi network using Android Network Service Discovery (NSD).
- TCP file transfer with a 256 KiB streaming buffer.
- Incoming-transfer approval prompt on the receiving device.
- SHA-256 integrity verification before the receiver confirms success.
- Received files are saved under Download/Miax_so on Android 10+.
- Offline HTML Snake and Memory mini-games.
- Developer / ownership screen: mmgg3yn-png.
- GitHub Actions workflow for debug and release APK builds.

## Important limitations
- Current discovery and transfer require both devices to be connected to the same local Wi-Fi network. The six-digit code is a short-range pairing secret; only share it with the intended sender.
- Wi-Fi Direct peer pairing, Bluetooth fallback, background/foreground-service transfers, multi-recipient transfer, and interrupted-transfer resume are not implemented yet. The receiver must remain open in the app while waiting for a transfer.
- A release APK produced by CI is unsigned for store distribution unless a signing key is configured. Do not install APKs from untrusted sources.
- Performance depends on the Wi-Fi hardware, access point, and both phones. No fixed speed is guaranteed.

## Build
Use JDK 17, Gradle 8.9, Android Gradle Plugin 8.7.3, and Android SDK platform 35. Run:
```sh
gradle assembleDebug assembleRelease
```

## Ownership
Developer / repository owner: **mmgg3yn-png**.
Copyright © 2026 Miax_so. All rights reserved.

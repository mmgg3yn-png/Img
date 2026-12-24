# Miax_so

Miax_so is an Android file-sharing app with offline mini-games.

## Android compatibility
- Minimum Android version: Android 6.0 (API 23).
- Pure Kotlin/JVM application code with no ABI-specific native libraries; intended for ARM32 and ARM64 Android devices.
- Build targets Android API 35.

## Implemented features
- Nearby-device discovery on the same Wi-Fi network using Android Network Service Discovery (NSD).
- Multi-file selection and sequential sending in one session.
- Encrypted TCP transfer using AES-256-GCM with per-transfer salt and PBKDF2-HMAC-SHA256 key derivation.
- Six-digit pairing code shown on the receiving phone and entered by the sender.
- Incoming-transfer approval prompt on the receiving device.
- SHA-256 integrity verification before the receiver confirms success.
- Temporary partial files are removed after failed transfers.
- Received files are saved under Download/Miax_so on Android 10+.
- Offline HTML Snake and Memory mini-games.
- Developer / ownership screen: mmgg3yn-png.
- GitHub Actions workflow for debug and release APK builds.

## Current limitations
- Discovery and transfer require both devices to be connected to the same local Wi-Fi network.
- Wi-Fi Direct peer pairing and Bluetooth fallback are not implemented.
- Transfers are not yet managed by a foreground service; keep Miax_so open while receiving.
- Interrupted-transfer resume and simultaneous multi-recipient sending are not implemented.
- A release APK produced by CI is not signed for store distribution unless a signing key is configured.
- Performance depends on the Wi-Fi hardware, access point, and both phones; no fixed speed is guaranteed.

## Build
Use JDK 17, Gradle 8.9, Android Gradle Plugin 8.7.3, and Android SDK platform 35:
```sh
gradle assembleDebug assembleRelease
```

## Ownership
Developer / repository owner: **mmgg3yn-png**.
Copyright © 2026 Miax_so. All rights reserved.

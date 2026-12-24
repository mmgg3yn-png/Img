# Miax_so

Miax_so is an Android file-sharing app with a Liquid Glass-inspired interface and offline mini-games.

## Compatibility
- Android 6.0+ (API 23+).
- Pure Kotlin/JVM app code with no native ABI-specific libraries; designed for ARM32 and ARM64.
- Built with JDK 17, Gradle 8.9 and Android SDK 35.

## Features currently in the project
- Liquid Glass-inspired translucent gradient cards, bright glass edges, elevation and touch-drag interaction.
- Nearby device discovery over the same Wi-Fi network using Android NSD.
- Six-digit receiver pairing code and incoming-transfer approval.
- Multi-file sending and folder selection (folder contents are sent as a file batch).
- AES-256-GCM authenticated encryption with per-transfer salt and PBKDF2-HMAC-SHA256.
- SHA-256 file integrity verification before successful completion.
- Pause, resume and cancel controls for an active sending session.
- Local transfer history stored on-device.
- Received files saved to Download/Miax_so on Android 10+.
- Offline Snake and Memory mini-games.
- Developer credits: mmgg3yn-png.
- GitHub Actions builds debug and release APK artifacts.

## Important limitations
- Device discovery and transfer currently require both phones to be on the same Wi-Fi network.
- Pause/resume applies to a live transfer session; reconnecting after a dropped connection and continuing from a saved byte offset is not implemented yet.
- Wi-Fi Direct connection setup and Bluetooth fallback are not implemented yet.
- The foreground notification is started for receive mode, but the transfer engine is still hosted by the activity; background survival after the activity/process is removed is not guaranteed.
- Multi-recipient simultaneous transfer is not implemented.
- A release APK is not store-signed unless a signing key is configured.
- Actual transfer speed and reliability require testing between two physical Android devices.

## Build
```sh
gradle assembleDebug assembleRelease
```

## Ownership
Developer / repository owner: **mmgg3yn-png**.  
Copyright © 2026 Miax_so. All rights reserved.

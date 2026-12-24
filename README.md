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
- Multi-file sending and folder selection; nested subfolder paths are preserved at the receiver.
- AES-256-GCM authenticated encryption with per-transfer salt and PBKDF2-HMAC-SHA256.
- SHA-256 file integrity verification before successful completion.
- Pause, resume and cancel controls for an active sending session.
- Resumable transfers: interrupted transfers retain a partial file and negotiate a verified byte offset on the next attempt.
- Bluetooth RFCOMM fallback for devices already paired in Android Bluetooth settings.
- Foreground notification while sending or receiving to improve survival when the app is backgrounded.
- Local transfer history stored on-device.
- Received files saved to Download/Miax_so on Android 10+.
- Offline Snake and Memory mini-games.
- Developer credits: mmgg3yn-png.
- GitHub Actions builds debug and release APK artifacts.

## Important limitations
- Wi-Fi discovery still requires both phones on the same Wi-Fi network. Bluetooth transfer works only after the two phones are paired in Android Bluetooth settings.
- Wi-Fi Direct setup is not implemented yet.
- Resume is negotiated from a saved partial file, but it still needs physical-device interruption/reconnect testing. Unknown-size content providers restart from zero.
- The foreground service improves background priority, but the transfer engine is not yet fully owned/recreated by the service; process death or force-stop can still interrupt a transfer.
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

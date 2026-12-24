# Miax_so

A fast, privacy-first Android file sharing app with offline mini-games.

## Targets
- Android ARM32 and ARM64 (pure Kotlin/JVM app; no native ABI restriction).
- Nearby device discovery and direct local transfers.
- Resumable, integrity-checked file transfer.
- Offline HTML mini-games.

## Project status
Early foundation. The current source includes an Android project skeleton, a first home screen, connectivity permissions, and an offline Snake prototype. Nearby discovery and the production transfer engine are not implemented yet.

## Build
Open this repository in Android Studio with JDK 17 and Android Gradle Plugin 8.7.3, then build the `app` module.

## Ownership
Independent project. Developer/owner: **mmgg3yn-png**.
Copyright © 2026 Miax_so. All rights reserved.

## Security
Transfers are planned to use authenticated peer pairing, encrypted transport, and file integrity verification. This early foundation is not yet a production-ready transfer tool.

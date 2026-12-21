# Mora Ultimate Launcher

An open-source Android launcher concept by Mora, built with Kotlin and Jetpack Compose.

> **Status: MVP 0.2.0** — early development. It can be selected as the Android Home app, but should be tested before daily use.

## Current features
- Registers as an Android HOME launcher
- Dark purple Mora home screen
- App drawer with app-name search
- Launches installed apps
- Pin and unpin favorite apps
- Favorites persist locally across app restarts
- Adaptive app grids

## Roadmap
- [ ] Home-screen widgets / widget host
- [ ] Icon pack support
- [ ] Gesture customization
- [ ] Drawer modes and app categories
- [ ] Material You dynamic color and theme engine
- [ ] Adaptive animations and performance refinements
- [ ] Optional Mora Shield integration through documented interfaces

## Build
Requirements: JDK 17 and Android SDK 35.

Open the project in Android Studio and sync Gradle, or build from a machine with Gradle 8.9 installed:

```bash
gradle assembleDebug
```

The GitHub Actions workflow builds a debug APK and uploads it as the `MoraUltimate-debug` artifact when the build succeeds.

## License
MIT

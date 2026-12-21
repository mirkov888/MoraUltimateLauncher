# Mora Ultimate Launcher

An open-source Android launcher concept by Mora, built with Kotlin and Jetpack Compose.

> **Status: MVP 0.1.0** — starter implementation. Not feature-parity with established launchers yet; test before daily use.

## MVP features
- Registers as an Android HOME launcher
- Dark purple Mora home screen
- App drawer for launchable apps
- App name search/filter
- Tap to launch installed apps
- Basic settings placeholder

## Roadmap
- [ ] Persist home layout and favorites
- [ ] Home-screen widgets / widget host
- [ ] Icon pack support
- [ ] Gesture customization
- [ ] Drawer modes and app categories
- [ ] Material You dynamic color and theme engine
- [ ] Adaptive animations and performance refinements
- [ ] Optional Mora Shield integration via documented interfaces

## Build
Requirements: Android Studio, JDK 17, Android SDK 35.

1. Open this repository in Android Studio and sync Gradle.
2. Build via **Build > Build APK(s)** or run `gradle assembleDebug`.
3. Install the debug APK and select **Mora Ultimate** as the default Home app.

GitHub Actions is configured to build a debug APK and upload it as a workflow artifact.

## License
MIT

# Aqari AI — Native Android

A real Android application built with Kotlin and Jetpack Compose. It does not embed the website in a WebView.

## Project
- Native UI: Jetpack Compose + Material 3
- Language: Kotlin
- Min Android: Android 7.0 (API 24)
- Backend: existing Aqari AI Render API
- Website remains unchanged.

## Build
Open this `android` directory in Android Studio (Ladybug or newer), let Gradle sync, then run the app or build:
```bash
gradle :app:assembleDebug
```

GitHub Actions builds a debug APK and publishes it as an artifact for testing.

## Implementation status
This is the native foundation and first feature pass. Screens are native Compose components and connect to the existing backend where implemented. Website parity requires porting and validating each existing workflow before calling the app feature-complete.

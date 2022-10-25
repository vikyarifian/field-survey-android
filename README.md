# Field Survey Android

Android application for internal field technicians to conduct site surveys, perform asset checks, and capture photo evidence with GPS and timestamp overlays in remote or offline locations.

Built for internal deployment across company-managed mobile devices (MDM).

## Features

* **Offline Form Filling:** Fills survey forms in areas with limited or no connectivity with automatic local draft saving.
* **In-App Camera Capture:** Uses CameraX to capture photo evidence embedded with current GPS coordinates and timestamp overlays.
* **Dynamic Checklist Templates:** Adjusts inspection checklists based on scanned asset barcode / tag lookup.
* **Sync Queue & Background Upload:** Stores submissions locally when offline and pushes data/photos automatically once connected.
* **Survey History & Filtering:** View completed and pending surveys filtered by date or status.
* **Local Report Preview:** Review survey findings and captured images prior to final submission.

## Tech Stack

* **Language:** Kotlin 1.7
* **UI Framework:** Jetpack Compose 1.0
* **Camera:** CameraX 1.0
* **Storage:** Room Database / SharedPreferences for offline drafts
* **Build Tool:** Gradle

## Prerequisites

* Android Studio Chipmunk (2021.2.1) or newer
* JDK 11
* Android SDK API Level 21 (Android 5.0) or higher (Target SDK 31)

## Setup & Building

1. Clone the repository:
   ```bash
   git clone https://github.com/company-internal/field-survey-android.git
   cd field-survey-android
   ```

2. Open the project in Android Studio.

3. Create or update `local.properties` with your Android SDK path:
   ```properties
   sdk.dir=/Users/username/Library/Android/sdk
   ```

4. Build the debug APK:
   ```bash
   ./gradlew assembleDebug
   ```

5. Generate production release APK:
   ```bash
   ./gradlew assembleRelease
   ```

## Deployment

The compiled APK can be sideloaded directly onto field technician devices via ADB or pushed using internal Corporate Mobile Device Management (MDM).

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Screenshots

`[ Screenshot Placeholder: Main Survey Checklist & Camera Overlay Screen ]`
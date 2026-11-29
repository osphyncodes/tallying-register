# Tallying Register

Tallying Register is an offline Android app for organizing projects into sections and recording counts against daily, weekly, or monthly reporting periods. Reports, tally history, and templates are stored locally on the device.

## Features

- Create projects with a selected reporting frequency and first reporting period.
- Organize projects into sections and tallyable elements. Duplicate sections and start the copied elements at zero.
- Switch between sections from the tally screen.
- Create, edit, complete, reopen, and delete reporting periods.
- Select daily dates, Monday-starting weeks, or a month and year. Future reporting periods are not allowed.
- Review report summaries and tally history; export reports as CSV, PDF, or Excel (`.xlsx`).
- Create and restore JSON backups, optionally protected with a password.
- Schedule encrypted automatic backups in private app storage or a folder selected by the user.
- Reuse project structures with templates.
- Protect access with a PIN and, where supported, biometric authentication.

## Reporting periods

Weekly periods begin on Monday. You can select a Monday even if that week has not finished, provided it is not in the future. The app displays weekly periods as a date range (for example, `30 - 06 Dec 2026`) and monthly periods as an abbreviated month and year (for example, `Dec 2026`).

## Build and run

Open the project in Android Studio and run the `app` configuration on a device or emulator. The project uses the Gradle wrapper and requires Android SDK 36; the app supports Android 8.0 (API 26) and later.

From the project root, build a debug APK with:

```shell
./gradlew assembleDebug
```

On Windows, use:

```powershell
.\gradlew.bat assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`.

## Tests

Run unit tests:

```shell
./gradlew testDebugUnitTest
```

Run instrumented tests with a connected Android device or emulator:

```shell
./gradlew connectedDebugAndroidTest
```

## Data and backups

Project data is stored locally using Room; the app does not require an account or network connection for tallying and reporting. User-created backups are saved through Android's system document picker. Password-protected backups use AES-GCM encryption. Automatic backups use Android Keystore encryption and can only be restored on the same device; the worker retains the five most recent automatic backups.

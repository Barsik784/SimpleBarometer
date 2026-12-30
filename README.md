<p align="center">
  <img src="banner_Barometer.png" alt="SimpleBarometer banner" width="100%">
</p>
An open-source Android barometric pressure logger with live charts.

## Download

Download the latest APK from
[GitHub Releases](https://github.com/Barsik784/SimpleBarometer/releases/).

## Features

- Reads atmospheric pressure from the device's pressure sensor.
- Collects sensor readings continuously while recording.
- Calculates one average pressure value every 5 seconds.
- Stores measurements locally.
- Displays a live-updating pressure chart.
- Supports multiple chart time windows and horizontal zoom.
- Exports recorded measurements to CSV.
- Supports background recording through a foreground service.

## Requirements

- Android device with a pressure sensor (barometer).
- Android 8.0 (API 26) or newer.
- Android SDK and a compatible JDK.
- Gradle.

## Build

Clone the repository and run:

    ./gradlew assembleDebug

The debug APK is generated under:

    app/build/outputs/apk/debug/

For a release build:

    ./gradlew assembleRelease

Release signing must be configured separately. Do not commit signing keys
or passwords to the repository.

## Data and privacy

Measurements are stored locally by the application.

Review the Android manifest and application source code to verify all
permissions, data flows, and background-service behavior before release.

## Appearance

<p align="left">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/main_screen_en.png" width="300" alt="Main screen">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/about_en_.png" width="300" alt="Settings screen">
</p>

## License

SimpleBarometer source code is licensed under the MIT License.
See [LICENSE](LICENSE) and [NOTICE](NOTICE).

Third-party libraries, tools, and assets retain their own licenses.

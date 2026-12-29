# Beeper for Android

Drop a pin on the map and follow the beeps. Beeper starts sounding within 300 feet of the pin and speeds up as you get closer. [Listen to the nine-second preview](Beeper-preview.wav) or use **Test beep** in the app.

For Android 8.0 or newer, [build the APK](#build-and-verify), transfer it to your phone, and open it to install.

## Track a pin

1. Tap the location button at the top right of the map to go to your position. The first map opens in Austin, Texas, until you pick a location. You can also pan, pinch to zoom, or search for a place or decimal coordinates such as `30.26821, -97.75791`.
2. Tap the target on the map, or move it under the crosshair and press **Drop pin**. Tap again to move it. The circle marks the 300-foot radius.
3. Press **Start tracking**. Grant precise location while using the app. Allow notifications for a Stop control while the screen is locked. Use the phone’s media volume for the beeps. Connected headphones or Bluetooth speakers may play the sound.
4. Walk toward the pin. A short electronic pulse starts at 300 feet and speeds up from one pulse every 1.8 seconds to about 6.7 pulses per second. The sound stops outside the circle. Choose **Receiver** to hide the map and distance and follow the beeps and flashing lamp.
5. Press **Stop tracking** in the app or **Stop** in the notification. The last pin stays on the phone until you tap the trash button. Stop tracking when finished to save battery.

## GPS and maps

Beeper uses straight-line horizontal distance from the phone to a fixed point. GPS drift can move the apparent boundary and affect the closest reading, especially indoors. The sound pauses for fixes older than 15 seconds or with reported uncertainty greater than 30 meters. The app never overrides the phone’s media volume.

A foreground location service handles active tracking with the screen off. Phone-specific power restrictions can interrupt it. After a reboot or force stop, reopen the app and start tracking again.

Distance and tone calculations run on the device. The map uses [OpenStreetMap contributors’ data](https://www.openstreetmap.org/copyright) and standard Web Mercator coverage to roughly 85° north and south. Viewing uncached areas requests tiles online. Place names go to Android’s geocoder when available. Decimal coordinates can be entered locally. The receiver can continue with GPS without a network connection once a pin is set.

[Map screenshot](screenshots/map.png) · [Receiver screenshot](screenshots/receiver.png)

## Build and verify

Open the project in Android Studio or use the Gradle wrapper with JDK 17, Android SDK platform 36 and build tools 36.0.0. Set `JAVA_HOME` and `ANDROID_HOME` for command-line builds.

- Run `.\gradlew.bat testDebugUnitTest lintDebug assembleDebug` for a development build.
- Run `.\package.ps1` on Windows to test, build, sign and verify the release APK. Keep the local `.signing` directory private. Future updates use the same key and its password is protected by Windows DPAPI for the current Windows user. Debug and release builds have different signatures.
- The cadence curve, maximum GPS age, precision threshold and generated PCM waveform are in [Signal.java](app/src/main/java/app/beeper/receiver/Signal.java). The app includes [third-party license information](app/src/main/assets/third-party-licenses.txt).

Tests covered the timing curve, exact threshold, stale fixes, waveform, and simulated walks in an Android 14 emulator. Actual GPS accuracy, phone speaker playback and battery restrictions still need a field check on your device.

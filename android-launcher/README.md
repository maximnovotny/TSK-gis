# Simple Launcher

An Android home screen for the Honor 70 with three things on it: the time, a
**Camera** button and a **Photos** button. It needs no permissions and has no
dependencies. Labels follow the phone's language (English, Czech).

- The buttons open the phone's own camera and gallery apps. The Honor packages
  are tried first (`CAMERA_APPS` and `PHOTO_APPS` in `HomeActivity.java`), then
  whatever app the phone uses for that job.
- Opening the app from its icon asks to make it the home screen.
- **Hold the time** to open the home-app settings and switch back.
- The status bar is hidden; swipe down from the top to show it.

## Build

Needs JDK 17+, Gradle 8.13+ (8.x) and the Android SDK (platform 35).

    # once: create a signing key, and keep it, because updates need the same one
    keytool -genkeypair -keystore app/launcher.keystore -alias launcher \
        -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Simple Launcher"

    export ANDROID_HOME=/path/to/sdk
    export LAUNCHER_KEYSTORE_PASSWORD=...
    gradle assembleRelease

The APK is written to `app/build/outputs/apk/release/app-release.apk`. Set
`LAUNCHER_KEYSTORE` to use a key stored somewhere else. Keystores and APKs are
ignored by git.

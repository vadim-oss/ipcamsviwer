# IPCamsViewer

Android app for viewing IP camera streams in fullscreen grid mode.

## Requirements

- Android Studio
- JDK 17 or newer
- Android SDK with target SDK installed
- Android device, Android TV box/stick, or emulator with Android 9+

## Open Project

1. Open Android Studio.
2. Select `Open`.
3. Choose this project folder.
4. Wait until Gradle sync is finished.

## Run From Android Studio

1. Connect Android device or start emulator.
2. Select `app` run configuration.
3. Click `Run`.

## Build Debug APK

From project root:

```powershell
.\gradlew.bat :app:assembleDebug
```

Debug APK path:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## Install Debug APK

With device connected and USB debugging enabled:

```powershell
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Notes

- App starts in fullscreen mode.
- Camera list and app settings are stored locally.
- RTSP streams are played with LibVLC.
- Android TV launcher is supported.

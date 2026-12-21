# Restriction Helper

Offline Android app (Android 9+, built for Android 16 / API 36, tablet-friendly layout).
It shows the restrictions active on the device and lets you switch wallpaper and
volume back on without unblocking everything.

## Build the APK
1. Install Android Studio and open this folder (`RestrictionHelper`).
2. Let Gradle sync (needs internet once, for downloading dependencies). If Studio offers
   to update the Android Gradle Plugin or create the Gradle wrapper, accept.
3. Menu: Build > Build Bundle(s) / APK(s) > Build APK(s).
4. Copy `app/build/outputs/apk/debug/app-debug.apk` to the tablet and open it to install
   (allow "install unknown apps" for the file manager when asked).

## Make it the admin (needed to change restrictions)
An app can only change restrictions if it is the device (or profile) owner.
1. On the tablet enable Developer options > USB debugging.
2. Connect it to a computer and run:

       adb shell dpm set-device-owner com.example.restrictionhelper/.AdminReceiver

3. Open the app. The Status card should say it is the admin.

Common reasons step 2 fails:
- Another app is already device owner (only one is allowed). Restrictions set by that
  app can only be removed by that app, or by removing it as owner.
- Google/other accounts or extra users exist on the tablet. Remove them temporarily,
  run the command, then add them back.

## Notes
- No internet permission is requested; everything works offline.
- There is no separate "ringtone" restriction in Android, so the Ringtone button just
  opens the system Sound settings.

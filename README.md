# GO! Focus Lock

An Android app that adds an accessibility button. Press it and the app counts down **3 → 2 → 1**, then shows a white **GO!** on a black screen. Until the timer runs out (5 minutes by default), you can't use any other app.

## What it blocks while GO! is on
- Touches anywhere on the screen
- Home, Back and Recents (gestures or buttons): the GO! screen stays on top of everything
- The notification shade and quick settings, which close themselves if pulled down
- Restarting the phone: the lock comes back with the time that was left
- Opening Settings to switch the service off, because Settings can't be reached

What still works: the volume keys, the power button (screen off and on) and Emergency SOS (press power 5 times).

## Get the APK (no PC needed)
1. Create a free GitHub account, then make a new repository.
2. Upload every file in this folder, including the hidden `.github` folder.
3. Open the **Actions** tab. "Build APK" runs automatically and takes about 3 minutes.
4. Open the finished run and download **GO-Focus-Lock-apk**. Unzip it to get `GO-Focus-Lock.apk`.

You can also open the folder in Android Studio and choose Build → Build APK.

## Set it up on a Redmi 15 (HyperOS)
1. Install the APK and allow "install unknown apps" if the phone asks.
2. Open **GO! Focus Lock** and pick a lock length (5 minutes is the default).
3. Tap **Open accessibility settings**, then go to **Downloaded apps → GO! Focus Lock** and turn it **On**.
   - If you see "Restricted setting": in the app, tap **Open App info**, then ⋮ (top right) → **Allow restricted settings**, and try again.
4. In the same screen, turn on the **shortcut** and choose **Accessibility button**. A floating button appears on screen. That's your GO button.
5. Recommended: go to App info → Battery saver and choose **No restrictions** so HyperOS doesn't stop the service.
6. Press the floating button: 3, 2, 1, **GO!**

## Files
- `app/src/main/java/com/focuslock/go/FocusLockService.java`: the countdown, the lock screen and the blocking
- `app/src/main/java/com/focuslock/go/MainActivity.java`: the setup screen
- `app/src/main/res/xml/focus_lock_service.xml`: the accessibility settings (button and key blocking)

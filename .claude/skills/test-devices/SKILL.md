---
name: test-devices
description: Install, launch and drive Pallino on the test devices (the emulators and the Pixel 7 over wireless adb) to see a change working, take screenshots, or clean up test data there. Use whenever a build should go on a device or emulator, when a change needs checking in the real app, or when notes, lists and tasks left over from testing (edge cases, useless ones) get in the way.
---

# Pallino on the test devices

Use the user's preferred Pixel 10 (AVD `Pixel_10`) for routine emulator checks, and only one emulator per change.
Use the Pixel 7 only when the user requests installation or diagnosis.

Every device adb sees is for **testing**: the emulators above all (AVD `Pixel_10`, `emulator-5554`), and the Pixel 7
(Android 17, 1080x2400, density 420) over wireless adb. The user doesn't care what runs on them or what data they hold.
So, on any of them:

- install any build over the one there (debug, release, older ones), without asking;
- if an install is refused (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`: a different signing key), uninstall and install again,
  even though that wipes the app's data;
- make test notes, lists and tasks freely, and delete those that are edge cases or of no use any more, the ones there
  before you too; the Trash can be emptied, the settings changed to check something.

With more than one device a bare `adb` fails (and so does `scripts/check.sh --install`): always pass `-s`.

## Find it

```bash
adb=~/Android/Sdk/platform-tools/adb
emulator=emulator-5554                                      # $adb devices lists them; `$adb emu avd name` says which AVD
phone=$($adb devices | awk '/33151FDH20042Y/ {print $1}')   # mDNS name, e.g. adb-33151FDH20042Y-QQlEHy._adb-tls-connect._tcp
```

No emulator running: start one with `~/Android/Sdk/emulator/emulator -avd Pixel_10 -no-snapshot-save &` (in the
background) and wait for `$adb -s emulator-5554 wait-for-device`. No phone: wireless debugging is off or the pairing
expired. Try `$adb mdns services` once, then ask the user to turn on Wireless debugging (Settings → Developer options);
don't keep retrying.

The commands below use `$phone`; on an emulator use `$emulator` (its screen is 1080x2424).

## Build, install, launch

```bash
export JAVA_HOME=~/.local/share/JetBrains/Toolbox/apps/android-studio/jbr
./gradlew -q :app:assemblePlayDebug
$adb -s "$phone" install -r -t app/build/outputs/apk/play/debug/app-play-debug.apk
$adb -s "$phone" shell am start -n it.gabrielegroppo.pallino/com.gabriele.pallino.MainActivity
```

`./gradlew -q :app:assemblePlayRelease` gives `app/build/outputs/apk/play/release/app-play-release.apk`, signed with the release key
(`~/.android/pallino-release.properties`), like the GitHub releases: it doesn't install over a debug build (see above).
Check what's installed with `$adb -s "$phone" shell dumpsys package it.gabrielegroppo.pallino | grep -E "versionName|pkgFlags"`
(`DEBUGGABLE` is a debug build).

## Drive it

A black screenshot means the screen is off or locked. Wake it with `$adb -s "$phone" shell input keyevent KEYCODE_WAKEUP`
and `$adb -s "$phone" shell wm dismiss-keyguard`; if `dumpsys window | grep isKeyguardShowing` still says true, the lock
is a PIN or fingerprint, which adb can't get past: ask the user to unlock it (Developer options → Stay awake keeps it on
while charging) and don't retry. Put it back to sleep afterwards with `input keyevent KEYCODE_SLEEP`.

Keep screenshots in the session's scratchpad and look at them with Read:

```bash
$adb -s "$phone" exec-out screencap -p > <scratchpad>/screen.png
$adb -s "$phone" exec-out uiautomator dump /dev/tty | grep -o 'text="[^"]*"[^>]*bounds="[^"]*"'   # texts and where they are
$adb -s "$phone" shell input tap X Y            # screen pixels, from the bounds above
$adb -s "$phone" shell input text "Buy%smilk%s#shop"   # %s is a space
$adb -s "$phone" shell input keyevent KEYCODE_BACK
```

Notification destinations: `am start -n it.gabrielegroppo.pallino/com.gabriele.pallino.MainActivity --ei
com.gabriele.pallino.TASK <id>` or `--es com.gabriele.pallino.OPEN tasks|review`. Crashes: `$adb -s "$phone" logcat -d -b crash` (its own buffer: the last
lines of the main log lose them). Don't judge by `pidof`: "Pallino keeps stopping" keeps a dead process listed until it closes.

## Scripts that save writing it all again

`scripts/device.py` drives a device by what is on screen (`dump`, `tap TEXT`, `type`, `swipeto`, `wait TEXT SECONDS`,
`crashes`…), and `scripts/second_device.py` is another phone on a throwaway Pallino Cloud account, through the API: it
changes things while the app is open, and `state` shows what the server has. Run either with no arguments for its commands.

```bash
d=scripts/device.py; two=scripts/second_device.py
$two register
$d tap "Sign in to keep"; $d field 0; $d type "$($two field email)"; $d field 1; $d type "$($two field password)"
sid=$($two state | awk "/'Personal'/{print \$1}"); $two space-rename "$sid" "Renamed"; $d wait "Renamed" 30
$two delete-account
```

What went wrong before: the last field on screen may be New person rather than New project, so tap a field by name; a swipe
that starts on the keyboard types; a password field may not empty, so close and reopen its dialog. The public server is
`https://pallino-cloud.onrender.com`; the debug build proposes the computer, so write it in the sign-in form.
`scripts/smoke.py` in pallino-cloud checks that server through its API, with no device.

When done, say which build is on which device and what test data you left there or deleted.

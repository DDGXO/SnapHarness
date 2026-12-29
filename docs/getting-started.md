# Getting started

SnapHarness is built from source. We do not provide a ready-made
app to install; the build and the use of it are your
responsibility. Read [Security and warnings](security.md) before
you switch the transport to Tailscale.

## 1. Build the APK

Building the APK needs JDK 17, Android SDK platform 34, and Gradle
8.7 or newer.

```sh
cd android
gradle :app:assembleDebug
```

The debug APK is written to
`android/app/build/outputs/apk/debug/app-debug.apk`.

## 2. Install it on the phone

Enable Developer options and USB debugging on the phone, connect it
to the computer, and install:

```sh
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
```

Installing the app alone does not start the harness. The
accessibility service still has to be enabled in the next step.

## 3. Enable the accessibility service

On the phone, open **Settings -> Accessibility -> Installed apps ->
SnapHarness**, turn SnapHarness on, and accept the system
accessibility prompt. Menu names vary by OEM, but the service label
is **SnapHarness** and the package is `com.dgxohq.snapharness`.

## 4. Pick a transport

In the SnapHarness app, pick how the daemon is reached: **ADB** for
a USB cable, or **Tailscale** to reach the phone over your tailnet.
The app always shows the active mode and the address the daemon is
listening on. Details and troubleshooting are in
[Transport](transport.md).

Tailscale mode has no token and no authentication. Make sure
nobody else is on your tailnet before you select it, and use ADB
mode if your tailnet is not clean.

## 5. Grant permission groups

Grant the permission groups for the background domains you want,
inside the SnapHarness app. By design nothing turns on by itself:
each group is asked separately, never all at once, and a command
whose permission is off stops. What each group unlocks is in
[Permissions](permissions.md).

## 6. Send your first commands

With ADB, forward the daemon port and send one JSON object per
line:

```sh
adb forward tcp:49321 tcp:49321
printf '%s\n' '{"id":1,"cmd":"snapshot"}' | nc -w 5 127.0.0.1 49321
```

With Tailscale, send the same JSON line to the phone's Tailscale
address on port 49321:

```sh
printf '%s\n' '{"id":1,"cmd":"snapshot"}' | nc -w 5 <tailscale-address> 49321
```

A background command looks like this:

```json
{"id":2,"cmd":"set_alarm","hour":6,"minute":30}
{"id":3,"cmd":"search_contacts","text":"example"}
{"id":4,"cmd":"bg_status"}
```

Every background command per domain is listed in
[Background commands](background-commands.md). What Android does
not allow from the background is stated in [Limits](limits.md).

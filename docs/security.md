# Security and warnings

SnapHarness gives an AI agent real control over a real phone. Read
this page before you grant permissions or switch the transport to
Tailscale.

## Tailscale mode has no authentication

Tailscale mode uses no token and no login of any kind. Anyone who
can reach the phone's Tailscale address on port 49321 can send
commands to the daemon, and the daemon will run them with every
permission you have granted.

- Make sure nobody else is on your tailnet. Every device and every
  person you have shared your tailnet with can reach the daemon.
- Never share tailnet access with people you do not trust with the
  phone itself.
- Use your tailnet's access controls to limit who can reach the
  phone, or keep the transport on ADB if your tailnet is not clean.
- While Tailscale mode is selected, the daemon stays open to your
  tailnet. It does not close itself. Switch back to ADB mode when
  you are done.

ADB mode is the safe default: the daemon listens only on the phone
itself, and only the USB cable can reach it.

## Nothing turns on by itself

By design, nothing in SnapHarness is auto-enabled. Every permission
group is determined by you, one group at a time, inside the app or
in Android's settings:

- SMS, phone and call log, contacts, calendar, notification
  access, exact alarms, timer notifications, and Health Connect
  are separate groups. Grant only the domains you actually want.
- SnapHarness never asks for all permissions at once when the app
  opens, and never enables a group on its own.
- A command whose permission is off stops with
  `permission_required`. It does not open the app's UI on your
  screen as a fallback.

See [Permissions](permissions.md) for what each group unlocks.

## Build it yourself

We do not provide a ready-made app to install. There is no official
APK download. You build SnapHarness yourself from this source code,
and the build, the installation, and the use of it are your
responsibility. If someone offers you a prebuilt SnapHarness APK,
it did not come from us.

## What granted permissions expose

With the groups you grant, the daemon can read real personal data
from the phone:

- Contacts, calendar events, SMS messages, notifications, and the
  call log, per group granted.
- The accessibility service reads the current screen and can press
  elements, fill text, and scroll. That is the core of SnapHarness,
  and it is powerful: an agent driving it can see what is on the
  screen and act on it.
- Sending SMS and placing calls can cost money on your plan. Those
  commands require explicit confirmation, but the cost of a
  confirmed command is still yours.

Grant narrowly. A domain you never use is a domain that should stay
off.

## Your phone only

Install SnapHarness only on your own phone, or on a phone whose
owner has clearly agreed to it. Do not install it on someone else's
phone without the owner's permission.

## Experimental, no warranty

SnapHarness is experimental software. It has been tested with one
AI agent on a small number of Android phones. It comes with no
warranty and no guarantee that it works, or that it does what you
expect, on your device, Android version, or OEM skin. See
[Limits](limits.md) for what Android does not allow from the
background.

## Turning it off

To close the background path:

1. Switch the transport in the app back to **ADB**. The daemon
   stops listening on your tailnet at once.
2. Revoke the permission groups in Android's app permission
   settings. Commands in those domains stop from then on.
3. Turn off the SnapHarness accessibility service and notification
   access if you want the screen path closed too.

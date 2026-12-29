# Limits

What Android does not allow from the background, stated plainly.
SnapHarness reports these honestly instead of pretending success.

## Alarms

Android offers no public list of the Clock app's alarms.
`list_alarms` therefore shows alarms created through SnapHarness,
which records them itself. An alarm you created by hand in the
Clock app is not in that list, and id-based enable, update, and
delete do not apply to it. `dismiss_alarm` by hour and minute is
still sent to the Clock app and works for manual alarms.

## SMS deletion

Android only lets the default SMS app write or delete messages.
SnapHarness is not your default SMS app, so `delete_sms` usually
reports `blocked:true` with the reason. Reading and sending work
normally. Making SnapHarness the default SMS app just for deletion
is not recommended.

## Health Connect

Reading and writing health records needs Android 14 or newer and a
per-type grant inside the Health Connect app. On older Android,
`read_health` and `write_health_steps` stop with an error naming
the device API level. `health_status` always tells you where you
stand.

## Timers

Without the exact-alarm permission, timers wake inexactly and the
response says `exact:false`. Grant exact alarms in the app for
second-precise timers.

## Notifications

Dismiss, action, and reply work on notifications still active in
the shade while notification access is on. A notification that is
already gone, or one without a quick-reply action, is refused with
a clear error. Pressing a notification action can open the app
that created it; that is the action's own behavior.

## Calls

`call` starts the call without opening the dialer, but Android's
own in-call screen still appears. That surface belongs to the
system and cannot be hidden.

## Apps without a background path

Chat apps and anything else Android gives no API for still need
their UI. Those go through snapshot `@ref` commands on your
screen, with verified actions and the confirmation gate. Canvas,
game, and map screens that expose poor accessibility semantics may
need screenshot, OCR, or vision as a fallback.

## OEM behavior

Aggressive OEM builds can kill background services. If the daemon
stops answering, toggle the SnapHarness accessibility service off
and on. Root is never required; it is only an optional keepalive
aid on such builds.

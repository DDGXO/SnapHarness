# Permissions

Background commands run on permissions you grant, per group, inside
the SnapHarness app. By design nothing turns on by itself: every
group is determined by you, nothing is asked all at once when the
app opens, and SnapHarness never enables a group on its own. A
command whose permission is off stops with `permission_required`
and opens nothing on your screen. What each group exposes is
spelled out in [Security and warnings](security.md).

Check the current state any time:

```json
{"id":1,"cmd":"bg_status"}
```

## Groups

| Group | Unlocks |
| --- | --- |
| Accessibility service | Screen snapshots, `@ref` actions, verified taps and fills. The core of SnapHarness. |
| Calendar | `list_events`, `search_events`, `create_event`, `update_event`, `delete_event`. |
| Contacts | `list_contacts`, `search_contacts`, `create_contact`, `update_contact`, `delete_contact`. |
| SMS | `list_sms`, `read_sms`, `send_sms`, `delete_sms`. |
| Phone and call log | `call`, `list_call_log`, `delete_call_log`. |
| Notification access | `list_notifications`, `dismiss_notification`, `notification_action`, `reply_notification`. |
| Exact alarms | Timers that fire on the exact second. Without it, timers still run and report `exact:false`. |
| Timer notifications | The notification a finished timer rings with. |
| Health Connect | `read_health` and `write_health_steps`, per data type: steps, heart rate, sleep. |

Alarm commands themselves need no runtime permission group; Android
serves them through the Clock app without showing it.

## Granting

Open the SnapHarness app. Each group has its own button. Calendar
and contacts share one button; SMS, phone, notification access,
exact alarms, and timer notifications are separate.

Two groups live outside the app, by Android's design:

- **Notification access** opens the system notification-access
  settings. Turn SnapHarness on there. Notifications are readable
  from the next one that arrives.
- **Health Connect** permissions are granted per data type inside
  the Health Connect app. SnapHarness appears in its app list.

## Revoking

Turn any group off in Android's app permission settings. Commands
in that domain stop with `permission_required` from then on.
Nothing else changes, and no command silently falls back to opening
the app's UI on your screen.

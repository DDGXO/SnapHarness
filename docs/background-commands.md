# Background commands

Background commands run inside the SnapHarness app through Android
permissions and APIs. They do not open another app on your screen:
setting an alarm while a game is in front leaves the game in front.
The screen snapshot and `@ref` commands remain for apps that truly
need their UI.

Every request is one JSON object per line. Every response carries
`ok`, and background results arrive under `data`. If a permission is
off, the command stops with `permission_required` naming the domain
and permission. It never falls back to opening the UI quietly.

Start by checking what is available:

```json
{"id":1,"cmd":"bg_status"}
{"id":2,"cmd":"transport_status"}
```

## Alarm

| Command | Fields | Purpose |
| --- | --- | --- |
| `set_alarm` | `hour`, `minute`, `message?`, `days?` | Create an alarm, recorded by SnapHarness with an id. |
| `dismiss_alarm` | `id` or `hour` + `minute` | Turn an alarm off without opening the Clock app. |
| `enable_alarm` | `id` | Turn a recorded alarm back on. |
| `update_alarm` | `id` or `hour` + `minute`, `new_hour`, `new_minute`, `message?`, `days?` | Move an alarm, for example 06:00 to 06:30. |
| `delete_alarm` | `id` | Delete a recorded alarm. |
| `snooze_alarm` | — | Snooze the currently ringing alarm. |
| `list_alarms` | — | List alarms created through SnapHarness. |
| `next_alarm` | — | Read back the next alarm time from Android. |

```json
{"id":3,"cmd":"set_alarm","hour":6,"minute":30}
{"id":4,"cmd":"update_alarm","hour":6,"minute":0,"new_hour":6,"new_minute":30}
{"id":5,"cmd":"next_alarm"}
```

## Timer

Timers run on SnapHarness's own engine, with a notification when
they finish. No app opens.

| Command | Fields | Purpose |
| --- | --- | --- |
| `set_timer` | `seconds`, `message?` | Start a timer. |
| `pause_timer` | `id` | Pause a running timer. |
| `resume_timer` | `id` | Resume a paused timer. |
| `cancel_timer` | `id` | Cancel a timer. |
| `timer_status` | `id` | Remaining time. |
| `list_timers` | — | All timers and their state. |

## Calendar

| Command | Fields | Purpose |
| --- | --- | --- |
| `list_events` | `days_ahead?`, `offset?`, `limit?` | Upcoming events, paged with `total` and `has_more`. |
| `search_events` | `text`, `offset?`, `limit?` | Search events by text. |
| `create_event` | `title`, `start_ms`, `end_ms`, `message?` | Add an event. |
| `update_event` | `event_id`, changed fields | Change an event. |
| `delete_event` | `event_id`, `confirm` | Delete an event. |

## Contacts

| Command | Fields | Purpose |
| --- | --- | --- |
| `list_contacts` | `offset?`, `limit?` | All contacts, paged up to 500 per page. |
| `search_contacts` | `text`, `offset?`, `limit?` | Search by name. |
| `create_contact` | `name`, `number` | Add a contact. |
| `update_contact` | `contact_id`, `name?`, `number?` | Change a contact. |
| `delete_contact` | `contact_id`, `confirm` | Delete a contact. |

Every row carries `contact_id`, so follow-up commands act on the
exact contact you read.

## SMS and phone

| Command | Fields | Purpose |
| --- | --- | --- |
| `list_sms` | `offset?`, `limit?` | Messages, paged, each with `sms_id`. |
| `read_sms` | `sms_id` or `text` | Read one message or search messages. |
| `send_sms` | `number`, `text`, `confirm` | Send a message. |
| `delete_sms` | `sms_id`, `confirm` | Delete a message, where Android allows it. |
| `call` | `number`, `confirm` | Start a call without opening the dialer. |
| `list_call_log` | `offset?`, `limit?` | Call history, paged, each with `call_id`. |
| `delete_call_log` | `call_id` or `all`, `confirm` | Delete call history entries. |

## Notifications

| Command | Fields | Purpose |
| --- | --- | --- |
| `list_notifications` | — | Active notifications with `key`, actions, and `can_reply`. |
| `dismiss_notification` | `key`, `confirm` | Clear a notification from the shade. |
| `notification_action` | `key`, `action_index` or `action_title`, `confirm` | Press a notification action. |
| `reply_notification` | `key`, `text`, `confirm` | Quick-reply where the notification offers it. |

## Health Connect

| Command | Fields | Purpose |
| --- | --- | --- |
| `health_status` | — | Availability and per-type permission state. |
| `read_health` | `type` (`steps`, `heart_rate`, `sleep`), `days?`, `limit?` | Read health records. |
| `write_health_steps` | `count`, `start_ms?`, `end_ms?`, `confirm` | Write a steps record. |

## Confirmation gate

Commands that destroy or send something require `confirm` equal to
the command name, and only after the owner approved that exact
action: `delete_event`, `delete_contact`, `delete_sms`,
`delete_call_log`, `send_sms`, `call`, `dismiss_notification`,
`notification_action`, `reply_notification`, and
`write_health_steps`.

```json
{"id":6,"cmd":"send_sms","number":"+620000000000","text":"hello","confirm":"send_sms"}
```

The token is not a substitute for owner approval. An agent must ask
first and must not invent confirmation.

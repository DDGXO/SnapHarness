---
name: snapharness
description: Operate an Android phone through SnapHarness snapshot refs. Use when an AI agent must inspect or control the owner's Android screen with semantic refs such as @search, universal fallback refs, verified tap/fill/scroll/swipe actions, redacted snapshots, and a confirmation gate for impactful actions. Root is not required.
---

# SnapHarness

Use SnapHarness to operate the owner's Android phone through compact screen
snapshots and element refs. Prefer refs over coordinates, screenshots, OCR, or
vision. The daemon is an Android `AccessibilityService`; root is not required
and is only an optional keepalive aid on aggressive OEM builds.

## Core loop

1. Check health before a new task or after any connection failure.
2. Take a snapshot.
3. Read the state header first: package, window, keyboard, orientation,
   screen, lock, generation, and session.
4. Choose a ref from that snapshot. Prefer a semantic alias; otherwise use the
   universal ref with the clearest role, label, subtitle, parent, resource,
   state, and actions.
5. Send one action with the snapshot `session` and `gen` when available.
6. Read `ok`, `error`, `message`, and the returned snapshot. The returned
   snapshot is the new source of truth.
7. Verify the postcondition in the new snapshot before claiming success:
   foreground package, search context, query text, result ref, dialog state,
   keyboard state, or the exact screen the owner asked for.
8. Repeat from the newest snapshot. Never reuse refs blindly after navigation,
   scrolling, rotation, keyboard changes, dialogs, or a daemon restart.

A command returning `ok:true` is not enough by itself. Claim success only when
the resulting snapshot proves the intended screen or state.

## Transport

The daemon listens on the phone at `127.0.0.1:49321`. In development, forward
it through ADB:

```sh
adb forward tcp:49321 tcp:49321
python3 -m sh_core.cli health
python3 -m sh_core.cli snapshot
```

Raw protocol is JSON-lines: one JSON object per line in each direction.

```json
{"id":1,"cmd":"health"}
{"id":2,"cmd":"snapshot"}
{"id":3,"cmd":"tap","ref":"@search","session":"<session>","gen":12}
{"id":4,"cmd":"fill","ref":"@search","text":"example","submit":false}
{"id":5,"cmd":"back"}
```

Keep one connection for a sequence when possible. If the connection drops,
re-forward the port, run `health`, take a fresh snapshot, and continue from
the new session. Old refs are invalid after a daemon restart.

## Background commands

Prefer the background route whenever the command has one. Background
commands run inside the SnapHarness app through Android permissions and
APIs; they never open an app on the owner's screen and need no snapshot.
Use the UI route only for apps that truly need their UI, such as chat apps.

Start with `bg_status` to see which permission groups are on, and
`transport_status` for the active transport (ADB loopback or the phone's
Tailscale address) and the daemon listen address.

Domains: alarm (`set_alarm`, `dismiss_alarm`, `enable_alarm`,
`delete_alarm`, `update_alarm`, `snooze_alarm`, `list_alarms`,
`next_alarm`), timer (`set_timer`, `cancel_timer`, `pause_timer`,
`resume_timer`, `timer_status`, `list_timers`), calendar (`list_events`,
`search_events`, `create_event`, `update_event`, `delete_event`), contacts
(`list_contacts`, `search_contacts`, `create_contact`, `update_contact`,
`delete_contact`), SMS (`list_sms`, `read_sms`, `send_sms`, `delete_sms`),
phone (`call`, `list_call_log`, `delete_call_log`), notifications
(`list_notifications`, `dismiss_notification`, `notification_action`,
`reply_notification`), Health Connect (`health_status`, `read_health`,
`write_health_steps`).

Rules:

- `permission_required` means stop and tell the owner which permission
  group to enable in the SnapHarness app. Never fall back to opening the
  app's UI on their screen without an explicit order for that incident.
- Destructive or sending commands require `"confirm":"<command>"` only
  after the owner explicitly approves that action and target.
- List commands page with `offset`/`limit`; read `total` and `has_more`
  instead of assuming one page is everything.
- Verify writes by reading back: `next_alarm` after alarm changes, a fresh
  list after create/update/delete.
- Honest limits: `list_alarms` only covers alarms created through
  SnapHarness (dismiss by hour/minute still reaches the Clock app);
  `delete_sms` is blocked unless SnapHarness is the default SMS app and
  reports `blocked:true`; Health Connect needs Android 14+ and per-type
  grants; notification actions only work while the notification is still
  in the shade.

## Reading snapshots

Snapshot lines look like:

```text
@search row "Search" parent=@chat-list [tap]
@chat-list list [scroll,swipe]
@result-example row "Example" sub="Example app" parent=@results-list [tap]
@install-example button "Install" parent=@result-example [tap]
```

Interpret each line as:

- Ref: the handle to act on, always starting with `@`.
- Role: `row`, `button`, `textfield`, `list`, `image`, `tab`, and similar.
- Label: visible or accessibility label.
- `sub=`: subtitle or child title that often carries the real item name.
- `parent=`: containing ref, useful for choosing between identical buttons.
- `res=`: resource leaf when exposed.
- State flags such as `focused`, `disabled`, `checked`, `selected`, or
  `password`.
- Actions in brackets, such as `[tap]`, `[fill]`, `[scroll,swipe]`, or
  `[longpress]`.

Context matters. A recommendation, suggestion, tab, header, and search result
are different things even when their labels match. Prefer refs whose alias and
parent prove the right context, for example `@result-*` inside a results list
over `@app-*` on a home surface or `@suggestion-*` in a suggestion list.

## Aliases and universal fallback

Semantic aliases are shortcuts, not a requirement. Common alias families
include:

- Search and navigation: `@search`, `@address-bar`, `@back`, `@close`,
  `@cancel`, `@menu`, `@more`, `@tabs`, `@settings`.
- Lists and items: `@chat-list`, `@chat-*`, `@contact-list`, `@contact-*`,
  `@file-list`, `@file-*`, `@folder-*`, `@media-grid`, `@media-*`,
  `@album-*`, `@conversation-list`, `@conversation-*`.
- Store/search results: `@app-*` for recommendations or installed entries,
  `@suggestion-*` for suggestions, `@result-*` for true results,
  `@search-query`, `@tab-search`, `@install-*`, `@update-*`.
- Input and dialer: `@message-input`, `@send`, `@digit-0` to `@digit-9`,
  `@digit-star`, `@digit-hash`, `@backspace`, `@dialpad`, `@call`.
- System and camera: `@notification-list`, `@notification-*`, `@toggle-*`,
  `@clear-all`, `@shutter`, `@switch-camera`, `@flash`, `@mode-*`.
- Keyboard and dialogs: `@key-*`, `@key-enter`, `@key-delete`, `@key-space`,
  `@key-shift`, `@allow`, `@deny`, `@save`, `@done`, `@next`, `@add`,
  `@edit`, `@share`, `@download`.

When no semantic alias fits, use universal fallback:

1. Scan refs by role and action first. A tappable row, button, image, or tab is
   a candidate; static text usually is not.
2. Match label and subtitle together. Item titles often live in `sub=`.
3. Use `parent=` to disambiguate repeated child buttons.
4. Use `res=` as a supporting clue, never as the only proof.
5. Use `find` when the snapshot is large or the target may be off-screen:

```json
{"id":6,"cmd":"find","text":"Example","action":"tap"}
{"id":7,"cmd":"find","role":"button","text":"Continue","exact":true}
{"id":8,"cmd":"find","resource":"search","clickable":true}
```

If `find` returns multiple plausible matches, inspect their parent, subtitle,
role, and context. Do not tap the first match just because it is first.

## Commands

| Command | Use |
| --- | --- |
| `health` | Verify daemon, binding, package, and screen state. |
| `snapshot` | Read the current screen as refs. |
| `find` | Search refs by `text`, `exact`, `role`, `resource`, `action`, `package`, `clickable`. |
| `tap` | Tap a ref and verify change. |
| `longpress` | Long-press a ref and verify change. |
| `fill` | Fill an editable ref; set `submit` only when submission is intended. |
| `scroll` | Scroll a scrollable ref in `down`, `up`, `left`, or `right`. |
| `swipe` | Swipe a ref or the screen in a direction. |
| `scroll_until` | Scroll until text appears; stops honestly when movement ends. |
| `find_and_tap` | Tap one unambiguous text/role/resource match. |
| `open_app` | Open an app target and verify foreground package. |
| `open_search` | Open a verified search results surface. |
| `open_url` | Open an `http` or `https` URL and verify host/package. |
| `back`, `home` | Navigate with postcondition checks. |
| `shade`, `recents`, `quick_settings` | Open system surfaces. |
| `orientation` | Read orientation state. |
| `wait_for` | Wait for `text`, `package`, `ref`, `screen`, `gone`, `keyboard`, `orientation`, or `lock`. |

Useful request fields:

- `session`, `gen`: snapshot origin for ref actions.
- `redacted`: mask private snapshot content.
- `confirm`: exact impactful-action token, only after owner approval.
- `wait`: postcondition object attached to an action or used by `wait_for`.

## Verified action patterns

### Search inside an app

1. Snapshot and find `@search` or the universal search field.
2. Tap it only if it is a row/button; if it is already a textfield, fill it.
3. Fill with `submit:false` when suggestions must be inspected.
4. Fill with `submit:true` only when submission is the intended next screen.
5. Verify the results context: query text, results list, result refs, and
   foreground package. A home recommendation with the same name is not a
   search result.

### Open an app or URL

Use `open_app` or `open_url`, then verify the foreground package and a
screen-specific ref. If a resolver, permission dialog, login wall, or update
prompt appears, report that state instead of pretending the target opened.

### Scroll to an item

Prefer `scroll_until` with distinctive text. If it returns not found, read the
final snapshot, check scroll direction and list context, and try a narrower
or broader text match. Do not loop forever; stop when the signature stops
changing or the owner-visible goal is impossible on that surface.

### Fill forms

Fill one field at a time and read back the returned snapshot. Submit only when
the owner asked for submission. Never enter passwords, verification codes,
payment data, or private messages unless the owner explicitly provided them
for that exact step.

## Errors and recovery

- `stale_ref`: the ref or session no longer matches the screen. Use the fresh
  snapshot in the response and choose a new ref.
- `timeout`: the waited condition did not arrive. Read the snapshot, check for
  loading, dialogs, keyboard, lock state, or wrong foreground package.
- `action_unverified`: the daemon could not prove the action changed the
  screen correctly. Inspect the new snapshot before retrying; do not repeat
  the same tap blindly.
- `ambiguous`: multiple matches are equally plausible. Narrow by parent,
  subtitle, role, resource, exact text, or ask the owner if the choice matters.
- `confirmation_required`: the target is an impactful action. Stop and ask
  the owner. Retry only with the exact token after explicit approval.
- `fill_unverified`: text entry or submission was not proven. Check whether a
  suggestion, keyboard, or new screen appeared; use the fresh snapshot refs.
- Connection refused or empty response: check ADB device state, re-run
  `adb forward tcp:49321 tcp:49321`, run `health`, and confirm the
  SnapHarness accessibility service is enabled and bound.

After reinstalling the APK, the system may stop or disable the old service
process. Re-enable SnapHarness accessibility if health fails, without turning
off other accessibility services.

## Redacted mode

Use redacted snapshots on sensitive screens: messages, contacts, mail,
photos, files, notifications, account pages, and any surface with private
names or content.

```json
{"id":9,"cmd":"snapshot","redacted":true}
{"id":10,"cmd":"tap","ref":"@e12","redacted":true}
```

Redacted mode masks private labels/subtitles, hides resource leaves, replaces
private alias slugs with generic refs, and keeps role/action/parent structure
usable. Password fields are always redacted. Do not report private names,
numbers, message text, file names, or photo details that appear outside
redacted mode unless the owner named them for the task.

## Confirmation gate and impactful actions

The daemon gates clearly detected impactful actions:

- `install`
- `update`
- `delete`
- `send`
- `call`
- `pay`
- `grant`

A plain tap on such a target returns `confirmation_required` with a fresh
snapshot and the detected action. The retry token must match exactly:

```json
{"id":11,"cmd":"tap","ref":"@install-example","confirm":"install"}
```

Rules:

- Ask the owner before sending messages, calling, installing, updating,
  deleting, paying, granting permissions, changing security settings, or
  submitting forms with real consequences.
- Approval covers only the named action and target. A new target or a new
  batch needs new approval.
- Never invent a confirmation token to bypass the gate.
- If the gate does not trigger but the action is still impactful, the same
  owner-approval rule applies.
- Stop at login walls, verification codes, payment screens, and permission
  prompts unless the owner explicitly directs that exact step.

## Fallbacks

Accessibility semantics are the normal path. Use screenshot, OCR, or vision
only when the surface exposes poor semantics, such as canvas, games, maps,
custom-drawn controls, or unlabeled icons. When a fallback is used, say so,
keep it scoped to that surface, and return to refs as soon as the next screen
exposes them.

Do not lock the owner's phone as part of routine testing. Screen-off, lock,
rotation, shade, recents, and system-surface checks need owner awareness when
they can interrupt the owner or require credentials to recover.

## Troubleshooting checklist

1. `adb devices` shows the phone as `device`.
2. `adb forward tcp:49321 tcp:49321` has been run for the current ADB session.
3. SnapHarness accessibility service is enabled and bound.
4. `health` returns `ok:true` with the expected package and screen state.
5. Snapshot header shows the intended package/window and lock state.
6. Refs come from the newest snapshot session/generation.
7. The target ref has the needed action in brackets.
8. The postcondition is visible in the returned snapshot.

If all checks pass and the app still exposes no useful refs, treat that app
surface as a semantics limitation, use the scoped visual fallback, and report
the limitation plainly.

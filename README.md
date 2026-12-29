<p align="center">
  <img src="assets/logo/snapharness-logo.svg" alt="SnapHarness logo" width="96">
</p>

<h1 align="center">SnapHarness</h1>

<p align="center">
  A phone harness for AI agents: semantic screen snapshots with
  element refs, plus background commands that never take your screen.
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-2FBF71" alt="License: MIT"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-2FBF71" alt="Android 8.0 or newer">
  <img src="https://img.shields.io/badge/root-not%20required-2FBF71" alt="Root not required">
</p>

SnapHarness turns your Android phone into something an AI agent can
operate precisely. The current screen becomes a compact snapshot of
element references such as `@search`, `@chat-list`, and
`@result-example`, so the agent acts on named elements instead of
guessing coordinates or taking repeated screenshots.

Commands that Android can serve through permissions and APIs run in
the background inside the SnapHarness app: setting an alarm, reading
the calendar, searching contacts, checking notifications. Setting an
alarm while you are in a game leaves the game in front. The screen is
only used for apps that truly need their UI, such as chat apps.

don't forget to read [WHY.md](WHY.md) :)

> SnapHarness is still experimental. It has been tested with one AI
> agent on a small number of Android phones. Some features may not
> work on other devices, Android versions, OEM skins, or apps.

## Highlights

- **Snapshot refs, not coordinates.** Every interactive element gets
  a stable semantic alias when possible, or an informative universal
  ref carrying role, label, subtitle, parent, and actions.
- **Background commands.** Alarm, timer, calendar, contacts, SMS,
  phone, call log, notifications, and Health Connect, each with add,
  change, delete, list, and on/off where the domain has state.
- **Two transports.** ADB forward over USB, or Tailscale straight to
  the phone. One setting in the app switches between them.
- **Verified actions.** A tap, fill, or scroll is checked against
  the resulting screen. Failure returns an honest error instead of a
  false success, and stale refs are rejected with a fresh snapshot.
- **Confirmation gate.** Install, delete, send, call, pay, and
  permission-grant targets stop and ask the owner first.
- **No root required.** The daemon is an Android accessibility
  service in the SnapHarness app. Root is only an optional keepalive
  aid on aggressive OEM builds.

## Security and warnings

Read this before you switch the transport to Tailscale.

- **Tailscale mode has no token and no authentication.** Anyone who
  can reach the phone's Tailscale address on port 49321 can send
  commands. Make sure nobody else is on your tailnet, and use ADB
  mode if your tailnet is not clean.
- **Nothing turns on by itself.** Every permission group is yours
  to grant, one group at a time, never all at once. A command whose
  permission is off stops.
- **Build it yourself.** We do not provide a ready-made app to
  install. You build SnapHarness from this source, and the build
  and the use of it are your responsibility.
- **Granted permissions expose real data**, and sending SMS or
  placing calls can cost money. Your phone only, experimental,
  no warranty.

The full version is in [Security and warnings](docs/security.md).

## Documentation

- [Getting started](docs/getting-started.md): build, install,
  enable, connect, and send your first commands.
- [Background commands](docs/background-commands.md): every
  background command per domain, with JSON examples and the
  confirmation gate.
- [Transport](docs/transport.md): ADB and Tailscale modes, how to
  connect, and troubleshooting.
- [Permissions](docs/permissions.md): permission groups, what each
  one unlocks, and how to grant them.
- [Security and warnings](docs/security.md): no authentication in
  Tailscale mode, permissions you control, and the rest of the
  warnings in full.
- [Limits](docs/limits.md): what Android does not allow from the
  background, stated plainly.
- [Agent skill](skills/snapharness/SKILL.md): the operating guide an
  AI agent follows when driving a phone through SnapHarness.

## Repository layout

- `android/` — the SnapHarness app and daemon,
  package `com.dgxohq.snapharness`.
- `sh_core/` — host-side Python model, alias, snapshot, protocol,
  and safety logic.
- `docs/` — user documentation.
- `skills/snapharness/` — agent skill for operating a phone through
  SnapHarness.
- `assets/logo/` — SnapHarness logo and app-icon assets.

## License

MIT. Copyright (c) 2026 Dream & Driven Generation eXperience
Operations (DGXO). See [LICENSE](LICENSE) for the full license text.

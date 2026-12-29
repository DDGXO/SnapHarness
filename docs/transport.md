# Transport

SnapHarness listens on port **49321**. One setting in the app picks
how you reach it. Changing the setting rebinds the daemon at once;
no reinstall, no restart of the phone. The app always shows the
active mode and the address the daemon is listening on.

## ADB mode

The daemon listens on `127.0.0.1:49321` on the phone itself. Reach
it through a USB cable:

```sh
adb forward tcp:49321 tcp:49321
printf '%s\n' '{"id":1,"cmd":"health"}' | nc -w 5 127.0.0.1 49321
```

This is the default. Nothing on any network can reach the daemon;
only the cable can. If the cable or ADB session drops, run the
forward command again.

## Tailscale mode

The daemon listens on the phone's Tailscale address, port 49321,
and nowhere else. It does not open to your Wi-Fi or mobile network.
Send JSON lines straight to that address from any device on your
tailnet:

```sh
printf '%s\n' '{"id":1,"cmd":"bg_status"}' | nc -w 5 <tailscale-address> 49321
```

The address is detected from the phone's own network interfaces, so
it follows the phone. If Tailscale is not connected, the daemon
listens on nothing and the app says so; the moment Tailscale
connects, the daemon binds by itself.

**Warning: this mode has no token and no authentication.** Anyone
who can reach the phone's Tailscale address on port 49321 can send
commands, with every permission you have granted. Make sure nobody
else is on your tailnet, never share tailnet access with people you
do not trust, and use ADB mode if your tailnet is not clean. While
this mode is selected, the daemon stays open to your tailnet. Read
[Security and warnings](security.md) before you use it.

## Checking the connection

```json
{"id":1,"cmd":"transport_status"}
{"id":2,"cmd":"health"}
```

`transport_status` reports the mode, the listening address, and the
port. `health` proves the daemon and accessibility service answer.

## Troubleshooting

### Connection refused in ADB mode

Check the SnapHarness accessibility service is enabled, then forward
again and retry `health`. Reinstalling the APK can stop the old
service process; enable the service again after install if the
system turned it off.

### Connection refused in Tailscale mode

Open the SnapHarness app and read the status line. It shows the
exact address the daemon listens on, or says the Tailscale address
was not found. Confirm Tailscale shows **Connected** on the phone,
confirm you are sending to that address and port 49321, and confirm
your tailnet allows the connection.

### The address changed

Tailscale addresses are stable per device, but a reinstalled
Tailscale app can get a new one. The app status line and
`transport_status` always show the current address.

### Refs went stale after reconnecting

A daemon restart starts a new session on purpose. Take a fresh
snapshot and use refs from the newest response.

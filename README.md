# Hiwa VPN

Android app shell with a WireGuard tunnel client and a shortcut to the official Proton VPN Android app.

## What works
- Persian purple/black Android interface.
- WireGuard configuration import and tunnel start/stop using the official WireGuard tunnel library.
- Shortcut to open Proton VPN if installed, or its official Google Play listing if it is not installed.

## Important limitations
- Hiwa VPN does **not** currently have its own free VPN servers.
- It does **not** automatically discover, authenticate to, or select Proton VPN servers.
- The Proton button opens the separate official Proton VPN app. The VPN connection is provided and controlled by that app, not by Hiwa VPN.
- The WireGuard mode inside Hiwa requires a valid configuration from a provider you trust. Do not import random public configurations: an unknown VPN operator can observe or manipulate unencrypted traffic.
- A secure one-tap VPN inside Hiwa requires a provider-supported SDK/API and authorization, or VPN servers that the project owner operates. A list of public endpoints is not a substitute for either.

## Build
The GitHub Actions workflow builds a debug APK on pushes to `main`. Download the `HiwaVPN-debug` artifact from the successful workflow run. This is a debug build, not a Play Store release.

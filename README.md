# Hiwa VPN

Standalone Android VPN client using the official WireGuard tunnel library.

## Features
- Persian purple/black interface.
- WireGuard tunnel runs inside Hiwa VPN.
- In-app access to VPNBook's free WireGuard configuration generator; generated configuration can be downloaded to Android Downloads and imported into Hiwa.
- Manual WireGuard configuration import and tunnel start/stop.

## Limitations and privacy
- VPNBook is an independent third-party provider, not operated by this project. Its published generator says configurations expire after 7 days and are limited to one device at a time.
- The provider operates the VPN exit server and can observe traffic metadata and unencrypted traffic. Use HTTPS for sensitive services and do not assume a third-party free server is equivalent to a personally operated server.
- Hiwa does not yet automatically discover and test multiple providers or silently select a server. The in-app generator is a practical free-server route, but generating and importing a configuration still requires user interaction.

## Build
GitHub Actions builds a debug APK on pushes to `main`. Download the `HiwaVPN-debug` artifact from a successful workflow run. This is a debug build, not a Play Store release.

# Hiwa VPN

A standalone Android VPN client built around the official WireGuard tunnel library.

## Current functionality
- Persian purple/black Android interface.
- WireGuard tunnel runs inside Hiwa VPN; it does not open another VPN app.
- Import a WireGuard configuration and start or stop the tunnel from Hiwa.

## Important limitations
- Hiwa VPN does **not** yet operate or include its own free VPN servers.
- Automatic discovery and selection of trusted free servers is not available yet.
- Until an authorized VPN provider integration or project-operated servers are available, a valid WireGuard configuration is required to establish a connection.
- Public, randomly collected VPN configurations are not treated as safe server options. An unknown VPN operator may observe or manipulate unencrypted traffic.

A genuine one-tap free VPN requires real server infrastructure and permission to use it. The app must not report a connection when no real server is configured.

## Build
The GitHub Actions workflow builds a debug APK on pushes to `main`. Download the `HiwaVPN-debug` artifact from a successful workflow run. This is a debug build, not a Play Store release.

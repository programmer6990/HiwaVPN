# Hiwa VPN

Android starter project for Hiwa VPN.

## Current status

- Purple/black Persian starter screen is in place.
- GitHub Actions workflow is configured to build a debug APK on pushes to `main` and on manual dispatch.
- **This is not yet a functioning VPN client.** The WireGuard tunnel engine, trusted configuration sources, server validation, latency/speed checks, and automatic server selection still need to be implemented and tested.
- Public VPN endpoints are not guaranteed to be free, safe, available, or suitable for automatic use.

## Build

Open the repository's **Actions** tab and run **Build Hiwa VPN APK**, or push a commit to `main`. When the workflow succeeds, download the `HiwaVPN-debug` artifact from that workflow run.

The APK is a debug build and is not a Play Store release.

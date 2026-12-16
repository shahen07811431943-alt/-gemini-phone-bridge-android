# Virtual container engine evaluation

This branch vendors the upstream Renjana Android virtual-container project as a Git submodule.

- Upstream: https://github.com/josskixg/renjana
- Pinned upstream commit: 14302a57cd66114c6979acf7ca56c97f845a6841
- Upstream license: Apache-2.0 (see vendor/renjana/LICENSE)
- Upstream baseline: Android 10+ (minSdk 29), JDK 17, AGP 8.5.0, Kotlin 1.9.20, compileSdk 34.
- Main capabilities claimed upstream: virtual APK loading, stub Activity hosting, subprocesses, split APK handling, per-app storage, and GMS-related integration.

## Important: this is an engine source import, not a completed Gemini container

The submodule is pinned for review and integration. It is not yet linked into the host app's Gradle build, and the host app does not yet launch Gemini inside a virtual Activity. Do not describe this branch as a working embedded Gemini APK until the build and on-device tests pass.

## Gemini integration plan

1. Keep the official Gemini package/APK and Google components intact; obtain/install the app through a user-authorized, supported installation flow. Do not redistribute Google's APK inside this repository.
2. First run a compatibility test of Gemini inside the unmodified Renjana guest runtime on the target Android 15 device. Check login, network, notifications, audio/microphone, deep links, and process restart.
3. Integrate only the minimum required runtime modules into the existing host app after the standalone upstream build is verified.
4. Add an explicit in-container event bridge for user-visible Accessibility events and user-approved actions. Store logs locally, make capture opt-in, and provide pause/export/delete controls.
5. Keep actual execution evidence separate from Gemini's textual claims. Record action requested, action dispatched, observed UI result, and success/failure independently.

## Security and compatibility boundaries

The upstream project advertises fingerprint/signature spoofing and anti-detection features. These are not required for ordinary app hosting and must remain disabled/excluded. Do not bypass Play Integrity, hardware-backed attestation, anti-virtualization controls, secure-window restrictions, or app licensing. If Gemini refuses to run in a virtual environment, stop and report the compatibility result rather than defeating its protections.

Renjana's README claims broad app compatibility, but the repository does not provide a verified Gemini-specific test. Gemini support therefore remains unconfirmed until tested on the target device.

## Build note

GitHub Actions checks out this repository with submodules enabled so the exact pinned upstream source is present at `vendor/renjana`. The current Android APK job still builds only the host app; a separate upstream build/test stage must be added after dependency and SDK requirements are reconciled.

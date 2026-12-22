# Phase 00/01 — acceptance
Status: implementation draft; build and device acceptance pending.
- Build debug APK with SDK 35 / Gradle 8.9 / JDK 17.
- Install on Android 13 and grant microphone permission.
- Pair A2DP speaker; verify built-in mic and actual routed device.
- Verify no speaker output when no Bluetooth device is connected.
- Verify continuous mode, PTT release/cancel, gain, output attenuation, meter.
- Disconnect speaker during speech; check for local speaker leakage.
- Test notification stop, screen off, phone call/audio focus loss, rapid start/stop.
- Measure acoustic end-to-end latency with external recorder; report median and p95.
- Run 60 minutes and record dropouts, temperature, battery and crashes.
- Test multiple phone/speaker combinations. Do not claim compatibility before testing.
Phase 02: harden session lifecycle, routing callbacks, PTT warm stream, DSP and diagnostics.

R2 normative acceptance additions: docs/master/07_Test_Acceptance.md. All tests NOT RUN.
R3: normative T15–T17 and updated T01 in master/07_Test_Acceptance.md; all NOT RUN.

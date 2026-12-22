# BlueMic PA — Unified Project v0.1.1 / R2

สถานะ: Draft; Phase 00/01 ยังไม่ผ่านการตรวจรับ; ไม่มี APK ในชุดนี้

## เริ่มต้น
- [Master documentation](docs/master/README.md)
- [Agent rules](AGENTS.md)
- [Phase status](phases/README.md)
- [Build guide](docs/master/06_Build_Release.md)
- [Test plan](docs/TEST_PLAN.md)
- [Review template](reviews/README.md)
- [Release evidence](releases/README.md)
- [Changelog](CHANGELOG.md)

นำไฟล์ภายในโฟลเดอร์นี้ขึ้น GitHub ที่ repository root รวม .github และ .gitignore; workflow อยู่ที่ .github/workflows/build-apk.yml

# BlueMic PA — POC 0.1.1
Android 13+ / Kotlin / native Android Views (no external UI dependencies).
## Build
Install Android Studio, JDK 17, Android SDK 35. Open this folder as a Gradle project.
Use Gradle 8.9 (installed locally or configured in IDE); sync, then Build APK(s).
CLI with installed Gradle: `gradle :app:assembleDebug`.
APK: app/build/outputs/apk/debug/app-debug.apk.
No Gradle wrapper or compiled APK is included.
## Use
Pair an A2DP speaker in Android settings. Open app, grant microphone permission,
then press continuous or hold PTT. First permission grant requires pressing again.
Start with low speaker volume. Keep phone away from speaker.
## Limits
Uncompiled and untested on hardware. Android routing is advisory, and route changes
can race buffered playback; no guarantee of zero audio leakage. PTT starts a cold
audio session and may clip initial speech. Stop may leave Bluetooth buffered audio.
Only first A2DP output is selected. Gain is software gain, output slider is PCM
attenuation, not hardware volume. High-pass and hard peak clamp only; no adaptive
anti-feedback, noise suppression, chime, recording, or automatic reconnect.
No network permission. No audio files saved.

## R2 review status
Read [remediation matrix](reviews/REMEDIATION_R2.md) before build. Phase 00/01 remain blocked. CI produces APK, hash, commit and build log. No APK included.

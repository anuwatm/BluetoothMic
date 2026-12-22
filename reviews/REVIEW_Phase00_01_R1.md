# BlueMic PA — Independent Review Report (Phase 00–01)

> **Purpose**: Self-contained technical and documentation review of the BlueMic PA v0.1 / R1 baseline (`Phase 00` master docs + `Phase 01` POC source & CI config), formatted per `docs/master/11_Review_Handoff.md` for follow-up review, discussion, and remediation planning.

## Review Metadata

| Field | Value |
|---|---|
| **Project** | BlueMic PA (`com.bluemic.pa`, `v0.1.0` / R1) |
| **Phase Reviewed** | Phase 00 (Master Docs) & Phase 01 (POC Source + Build Config) |
| **Reviewer** | AI Independent Reviewer (Static Code + Documentation Audit) |
| **Commit** | `N/A — NOT A GIT REPO` (`.git` not initialized locally) |
| **Baseline Integrity** | Verified all 28 files against `MANIFEST.sha256` (`0 mismatches`) |
| **Review Date** | 2026-12-22 |
| **Build Evidence** | `NOT VERIFIED` (no local/CI build log, no APK, no Gradle wrapper) |
| **Hardware Test Evidence** | `NOT RUN` (T01–T11 all unexecuted) |
| **Verdict** | **REJECT / BLOCKED (Fix-Before-Gate)** |
| **Owner Decision** | `PENDING` |

---

## 1. Executive Summary & Architectural Sanity Check

### Project Intent
Turn an Android 13+ phone (`minSdk 33`, `targetSdk 35`, Kotlin, zero external UI dependencies) into an offline public-address (PA) microphone streaming from the built-in mic to a Bluetooth A2DP speaker, with zero local-speaker audio leakage, no `INTERNET` permission, and no audio recording in V1.

### Core Strategic & Architectural Observations
1. **Unproven Core Premise (NFR02 Latency vs. A2DP Physics)**:
   - `docs/master/01_Requirements.md` sets `NFR02` to `median <= 150 ms, p95 <= 200 ms` on a "reference device set" (not yet defined).
   - Standard Android Bluetooth A2DP (SBC/AAC) pipelines commonly exhibit `150–300 ms` end-to-end acoustic latency.
   - **Recommendation**: Execute `T01` (build), `T06` (leakage), and `T09` (external acoustic latency measurement) on real hardware *before* investing heavily in Phase 02–08 features, or confirm with the Owner whether NFR02 thresholds need adjustment.
2. **Simpler, Cleaner Session Architecture for `MicService.kt`**:
   - Currently, `MicService` stores mutable state in `companion object` `@Volatile` fields, keeps `AudioRecord`/`AudioTrack` as local variables inside `stream()`, and polls `routedDevice` inside the audio read/write loop.
   - Encapsulating active resources (`sessionId`, `activeOutputId`, `AudioRecord`, `AudioTrack`, `AudioFocusRequest`) inside an explicit `AudioSession` object with serialized start/stop and `AudioTrack.addOnRoutingChangedListener` adds only ~50 lines of Kotlin with zero new dependencies while eliminating **both** the local-leakage callback delay (`F01`) and worker-collision races (`F02`).

---

## 2. Findings Summary Table

| ID | Severity | Area | Summary | File(s) / Line(s) | Retest |
|---|---|---|---|---|---|
| **F01** | **Critical** | Routing / FR02 | A2DP disconnect callback cannot mute/flush `AudioTrack`; no `OnRoutingChangedListener`; high risk of local speaker leakage | `MicService.kt:22-28`, `MicService.kt:73-108` | T06 |
| **F02** | **Critical** | Lifecycle / R05 | Worker/session race on rapid stop/start + `worker` never reset + `ForegroundServiceDidNotStartInTimeException` crash risk on fast PTT tap | `MicService.kt:13-17,35-45,111-124`, `MainActivity.kt:55-62,90-95` | T05 |
| **F03** | **Critical** | Gate / Build / CI | No Git repository/commit SHA, no build verification, no Gradle wrapper, and CI workflow does not output APK SHA-256 | `releases/README.md`, `06_Build_Release.md:5-9`, `.github/workflows/build-apk.yml:22-29` | T01 |
| **F04** | **High** | Android 15 UI | `targetSdk = 35` enforces Edge-to-Edge, but `MainActivity` has no `WindowInsets` handling and uses raw `px` padding instead of `dp` | `app/build.gradle.kts:5`, `MainActivity.kt:39-47` | T11 |
| **F05** | **High** | Routing / Multi-BT | `AudioDeviceCallback` stops mic when *any* A2DP device disconnects, not just the active output device | `MicService.kt:22-28,54` | Custom / T06 |
| **F06** | **High** | Docs / Traceability | Missing test IDs for `NFR01` & `NFR04`, incomplete acceptance steps for `FR04`/`FR06`, undefined reference device set for `NFR02` | `01_Requirements.md`, `07_Test_Acceptance.md` | Doc Review |
| **F07** | **Medium** | UX / Spec Mismatch | Start/PTT buttons remain enabled when no A2DP connected (violates `04_UX_UI.md`); accidental PTT touch kills Live mode; PTT breaks TalkBack | `MainActivity.kt:25-33,54-62`, `04_UX_UI.md:8-10` | T03, T05 |
| **F08** | **Medium** | UI State / Meter | Gain/Volume SeekBars reset to 100%/50% on Activity recreate (desynced from `MicService`); meter is post-attenuation/post-clamp (max 88%, hides clipping) | `MainActivity.kt:67-83`, `MicService.kt:92-96` | T10 |
| **F09** | **Medium** | AudioFocus / Status | Uses `AUDIOFOCUS_GAIN_TRANSIENT` for 60-min live PA mode; worker loop can overwrite error status (`Bluetooth หลุด`/`Audio Focus`) before `finally` | `MicService.kt:59-61,88,116` | T07, T08 |
| **F10** | **Low** | Doc / UI Hygiene | Stale zip reference (`BlueMic_PA_GitHub_Build.zip`), hardcoded `"Android 13"` label despite SDK 33–35, `FLAG_KEEP_SCREEN_ON` stays active while `IDLE` | `06_Build_Release.md:8`, `MainActivity.kt:38,50` | Doc / UI check |

---

## 3. Detailed Findings

### [F01] Critical — Bluetooth Disconnect Cannot Mute/Flush `AudioTrack` Immediately (FR02 Blocker)
- **Location**:
  - `app/src/main/java/com/bluemic/pa/MicService.kt:22-28`
  - `app/src/main/java/com/bluemic/pa/MicService.kt:50-51`
  - `app/src/main/java/com/bluemic/pa/MicService.kt:73-108`
- **Why it matters**:
  When an A2DP speaker disconnects mid-announcement, Android immediately reroutes active `USAGE_MEDIA` `AudioTrack` playback to the phone's built-in speaker. Any buffered voice PCM plays out loud through the phone speaker and can trigger severe acoustic feedback.
- **Evidence (Code Trace)**:
  1. `rec` and `track` are local variables scoped inside `stream()` (`L50-51`), making them unreachable from `AudioDeviceCallback`.
  2. `onAudioDevicesRemoved()` (`L22-28`) only flips `alive = false`, updates `status`, and calls `stopSelf()`. It does **not** mute, pause, or flush `track`.
  3. Neither `track` nor `rec` registers an `AudioRouting.OnRoutingChangedListener`.
  4. The worker thread may be blocked inside `rec.read(buf, 0, buf.size)` (`L81`) or `track.write(..., WRITE_BLOCKING)` (`L103`) while `track` remains at volume `1.0f` until loop exit reaches `finally` (`L112`).
- **How to reproduce**:
  Start Live/PTT speaking into mic over A2DP, then power off or force-disconnect the Bluetooth speaker mid-word while recording the phone speaker with an external recorder (`T06`).
- **Remediation**:
  - Store active `AudioTrack` and `AudioRecord` references in a session object accessible to callbacks.
  - Register `track.addOnRoutingChangedListener` and `rec.addOnRoutingChangedListener`.
  - Immediately invoke `track.setVolume(0f)`, `track.pause()`, `track.flush()` inside both the routing listener (when `routedDevice?.id != activeOutputId`) and `onAudioDevicesRemoved` (when `activeOutputId` is removed).
- **Retest**: `T06` (10x disconnect during speech with external recorder).

---

### [F02] Critical — Worker/Session Lifecycle Race & Android 13–15 Foreground Service Crash Risk (FR03 / R05)
- **Location**:
  - `app/src/main/java/com/bluemic/pa/MicService.kt:13-17, 20, 35-45, 111-124`
  - `app/src/main/java/com/bluemic/pa/MainActivity.kt:55-62, 90-95`
- **Why it matters**:
  Rapid Start/Stop or quick PTT presses can corrupt shared UI state (showing "stopped" while mic is still streaming), cause overlapping `AudioRecord`/`AudioFocus` ownership, or crash the app with `ForegroundServiceDidNotStartInTimeException`.
- **Evidence (Code Trace)**:
  1. **Stale worker clobbers new session**: `onDestroy()` (`L120-124`) sets `alive = false` without joining `worker` or stopping `rec`/`track`. If the user taps Start immediately, Android creates a new `MicService` instance (`worker == null`) and starts Worker 2. When Worker 1 subsequently executes `finally` (`L111-118`), it writes to static `companion object` fields (`running = false`, `level = 0`, and `if (status == "กำลังประกาศ") status = "หยุดประกาศแล้ว"`), corrupting Worker 2's live state and calling `abandonAudioFocusRequest`.
  2. **Missing `startForeground()` on repeated `onStartCommand()`**: `worker` is never reset to `null` when `stream()` exits. If `startForegroundService()` arrives before `stopSelf()` destroys the service, `if (worker != null) return START_NOT_STICKY` (`L36`) returns without calling `startForeground()`.
  3. **Fast PTT tap race**: `MainActivity.kt:58-60` calls `startForegroundService()` on `ACTION_DOWN` and `stopService()` on `ACTION_UP`. A tap shorter than service startup latency (`<50 ms`) can race `stopService()` against `startForegroundService()` before `startForeground()` runs, triggering `RemoteServiceException$ForegroundServiceDidNotStartInTimeException` on Android 13–15.
- **How to reproduce**:
  Perform 30 rapid taps/releases on PTT and rapid toggles on the Live button (`T05`).
- **Remediation**:
  - Implement serialized start/stop state machine (`IDLE -> STARTING -> ROUTE_VERIFY -> LIVE -> STOPPING -> IDLE`) with a monotonic `sessionId`.
  - Always satisfy the `startForeground()` contract when started via `startForegroundService()`, or move PTT to an explicit armed/warm session (Phase 02 design) so PTT down/up toggles mute rather than cold-starting/destroying the FGS.
  - Guard all state mutations and `stopSelf()` in `finally` with `if (currentSessionId == sessionId)`.
- **Retest**: `T05` (30 rapid start/stop & PTT release/cancel cycles on Android 13–15).

---

### [F03] Critical — Missing Git History, Build Verification, and CI SHA-256 Evidence (Phase 00–01 Gate Blocker)
- **Location**:
  - Repository root (no `.git` directory)
  - `releases/README.md`
  - `docs/master/06_Build_Release.md:5-9`
  - `.github/workflows/build-apk.yml:22-29`
- **Why it matters**:
  Per `AGENTS.md`, `06_Build_Release.md`, `07_Test_Acceptance.md`, and `11_Review_Handoff.md`, no gate can close without a commit SHA, verified build log, APK SHA-256 hash, and real hardware evidence.
- **Evidence**:
  - `git rev-parse HEAD` fails (`fatal: not a git repository`).
  - No Gradle Wrapper (`gradlew` / `gradle/wrapper/gradle-wrapper.properties`) is present, increasing local build drift (`R07`).
  - `.github/workflows/build-apk.yml` uploads `dist/BlueMic_PA_v0.1.0.apk` but does **not** compute or log `sha256sum dist/BlueMic_PA_v0.1.0.apk`, even though `06_Build_Release.md:8` requires storing APK SHA-256.
- **Remediation**:
  - Initialize Git and commit the clean baseline.
  - Add a `sha256sum` step to `.github/workflows/build-apk.yml` (and consider adding Gradle Wrapper 8.9 with Owner approval).
  - Run build (CI or local JDK 17 / SDK 35 / Gradle 8.9) and archive commit SHA, build log, and APK SHA-256 in `releases/`.
- **Retest**: `T01`.

---

### [F04] High — Android 15 (`targetSdk = 35`) Edge-to-Edge Overlap & Raw Pixel Padding
- **Location**:
  - `app/build.gradle.kts:5` (`targetSdk = 35`)
  - `app/src/main/java/com/bluemic/pa/MainActivity.kt:39-47`
- **Why it matters**:
  On Android 15 (`API 35`), edge-to-edge display is enforced for apps targeting SDK 35. Without insets handling, the top title (`"BlueMic PA"`) will render behind the status bar/camera cutout and bottom controls behind the navigation bar. Additionally, `setPadding(32, 48, 32, 32)` uses raw pixels (~17 dp at 440 dpi), causing inconsistent sizing across screen densities.
- **Evidence**:
  `MainActivity.kt:41` sets `setPadding(32, 48, 32, 32)` and `L45` sets `setPadding(0, 12, 0, 12)` with no `DisplayMetrics.density` conversion, no `fitsSystemWindows = true`, and no `setOnApplyWindowInsetsListener`.
- **Remediation**:
  Add `View.setOnApplyWindowInsetsListener` applying `WindowInsets.Type.systemBars()` insets, and convert all paddings and button minimum heights to `dp` (touch targets `>= 48dp` per `04_UX_UI.md`).
- **Retest**: `T11` on Android 14 & Android 15 devices.

---

### [F05] High — `AudioDeviceCallback` Kills Active Session When Any Unrelated A2DP Device Disconnects
- **Location**:
  - `app/src/main/java/com/bluemic/pa/MicService.kt:22-28`
  - `app/src/main/java/com/bluemic/pa/MicService.kt:54`
- **Why it matters**:
  If two Bluetooth A2DP devices are connected (e.g., earbuds + PA speaker), disconnecting the idle earbuds terminates the live PA announcement.
- **Evidence**:
  `L24`: `if (removed.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP })` does not compare `it.id` against the selected `out.id` from `L54`.
- **Remediation**:
  Store `activeOutputId = out.id` on the active session and only stop when `removed.any { it.id == activeOutputId }`.
- **Retest**: Pair two A2DP devices, stream to one, disconnect the other.

---

### [F06] High — Requirements-to-Test Traceability Gaps & Undefined NFR Thresholds (Phase 00)
- **Location**:
  - `docs/master/01_Requirements.md`
  - `docs/master/07_Test_Acceptance.md`
- **Why it matters**:
  Mandatory privacy/offline requirements have no mapped verification test, and ambiguous acceptance criteria prevent objective PASS/FAIL sign-off.
- **Evidence (Full Traceability Matrix)**:

| Req ID | Requirement Summary | Mapped Test(s) | Status / Gap |
|---|---|---|---|
| FR01 | Built-in mic, verify `routedDevice` | T04 | Covered |
| FR02 | A2DP only, no detectable local leakage | T03, T04, T06 | Covered (blocker) |
| FR03 | Live / PTT, cancel, rapid press | T05 | Covered |
| FR04 | Gain 0–200%, attenuation 0–100%, meter | T10 | **Gap**: T10 only mentions Gain min/max; omits attenuation 0–100% and meter checks |
| FR05 | Background 60 min screen off, notification stop | T07, T08 | Covered |
| FR06 | Audio focus loss stops and does not auto-resume | T08 | **Gap**: T08 does not explicitly verify no auto-resume after call ends / BT reconnect |
| FR07 | HPF + peak clamp, check clipping | T10 | **Gap**: T10 checks clipping/overflow; no check for 120 Hz HPF behavior |
| FR08 | Anti-feedback & chime (V1 post-POC) | None | Acceptable for Phase 01, but needs V1 test IDs planned |
| NFR01 | Offline, no `INTERNET` permission | **None** | **Gap**: Add explicit static APK manifest check (`aapt2 dump permissions`) |
| NFR02 | Latency `median <= 150 ms, p95 <= 200 ms` on reference set | T09 | **Gap**: Reference device set is never defined |
| NFR03 | 60 min stability, no crash/ANR, log dropouts/battery | T07 | **Gap**: No quantitative pass threshold for dropouts/temperature |
| NFR04 | Privacy: no PCM/audio saved to file | **None** | **Gap**: Add explicit test verifying no audio files in app storage and no PCM in logcat |

- **Remediation**:
  Update `07_Test_Acceptance.md` to add test cases for `NFR01` and `NFR04`, expand `T08`/`T10` assertions, and obtain Owner sign-off on the reference device list for `NFR02` before closing Phase 00.

---

### [F07] Medium — UI Behavior Contradicts `04_UX_UI.md` & Accidental PTT Touch Terminates Live Mode
- **Location**:
  - `app/src/main/java/com/bluemic/pa/MainActivity.kt:25-33, 54-62`
  - `docs/master/04_UX_UI.md:8-10`
- **Why it matters**:
  1. `04_UX_UI.md` requires `"Disconnected: ปิด start"`, yet both Live and PTT buttons remain enabled when no A2DP device is connected (causing unnecessary FGS startup just to fail).
  2. While Live mode is running, touching the PTT button skips `ACTION_DOWN` (`if (!MicService.running)` is false) but still executes `stopMic()` on `ACTION_UP`, killing the live announcement unexpectedly.
  3. `ptt` registers an empty click listener `{}` alongside `setOnTouchListener`, breaking TalkBack accessibility required by `04_UX_UI.md`.
- **Remediation**:
  Disable Live/PTT buttons when no A2DP output is detected, track active mode (`LIVE` vs `PTT`) so PTT release only stops a PTT session, and add proper accessibility labels/actions.

---

### [F08] Medium — Gain/Volume SeekBar State Desync & Misleading Post-Clamp Audio Meter
- **Location**:
  - `app/src/main/java/com/bluemic/pa/MainActivity.kt:67-83`
  - `app/src/main/java/com/bluemic/pa/MicService.kt:92-96`
- **Why it matters**:
  1. On screen rotation or Activity recreation while `MicService` is running, `MainActivity.onCreate()` hardcodes Gain `progress = 100` and Volume `progress = 50` instead of reading `MicService.gain` / `MicService.volume`, causing UI and audio state to diverge. Neither slider displays a numeric percentage.
  2. `level = (peak / 32768 * 100).toInt()` (`L96`) is computed *after* multiplying by `volume` and clamping to `±29000f`. Consequently, the meter can never exceed `88%` even during severe hard clipping, and lowering output attenuation hides input clipping. Polling every `250 ms` against `10 ms` updates also misses short speech peaks.
- **Remediation**:
  Initialize SeekBars from service state in `onCreate()`, display current `%` labels, compute meter level pre-attenuation (with a separate clip flag when `abs(filtered * gain) >= 29000f`), and apply short peak-hold/decay inside `MicService`.

---

### [F09] Medium — `AUDIOFOCUS_GAIN_TRANSIENT` for 60-Min Live Mode & Status Overwrite Race
- **Location**:
  - `app/src/main/java/com/bluemic/pa/MicService.kt:59-61, 88, 116`
- **Why it matters**:
  1. `AUDIOFOCUS_GAIN_TRANSIENT` is intended for brief audio prompts, not 60-minute continuous PA broadcasting (`FR05`/`T07`).
  2. When the main-thread Audio Focus listener or `AudioDeviceCallback` sets `alive = false; status = "<reason>"`, the worker thread can simultaneously execute `L88` (`status = "กำลังประกาศ"`), overwriting the error reason, and then `L116` (`if (status == "กำลังประกาศ") status = "หยุดประกาศแล้ว"`), hiding why the mic stopped.
- **Remediation**:
  Use `AUDIOFOCUS_GAIN` for continuous Live mode (and `AUDIOFOCUS_GAIN_TRANSIENT` for PTT if kept separate), and prevent the worker loop from updating `status` once `alive` is `false`.

---

### [F10] Low — Minor Documentation & UI Inconsistencies
- **Location**:
  - `docs/master/06_Build_Release.md:8`
  - `app/src/main/java/com/bluemic/pa/MainActivity.kt:38, 50`
- **Evidence**:
  - `06_Build_Release.md:8` references `BlueMic_PA_GitHub_Build.zip`, which does not exist in this consolidated repo.
  - `MainActivity.kt:50` displays hardcoded `"ไมโครโฟนประชาสัมพันธ์ • Android 13"` even though `minSdk = 33, targetSdk = 35` (Android 13–15).
  - `MainActivity.kt:38` keeps `FLAG_KEEP_SCREEN_ON` enabled permanently, even in `IDLE` state, increasing battery drain unnecessarily.
- **Remediation**:
  Remove the stale `.zip` reference in `06_Build_Release.md`, update the UI subtitle to `Android 13+`, and only toggle `FLAG_KEEP_SCREEN_ON` while streaming (or make it explicit).

---

## 4. Verified Static Checks (Passed)

These items were verified directly from source/config files (static inspection only — runtime still `NOT RUN`):
- **Offline / Privacy (`NFR01`, `NFR04` static)**: `AndroidManifest.xml` declares no `INTERNET` permission, sets `android:allowBackup="false"`, sets `MicService` `android:exported="false"`, and contains no disk I/O or PCM logging.
- **Baseline Checksum Integrity**: All 28 files match `MANIFEST.sha256` with `0` mismatches.
- **HPF Implementation (`MicService.kt:77-94`)**: First-order RC high-pass filter `alpha = 1 / (1 + 2π * 120 / 48000)` and recurrence `filtered = alpha * (filtered + x - previous)` are mathematically sound.
- **Zero External Dependencies (`02_Architecture.md`)**: `app/build.gradle.kts` adds no third-party UI or audio libraries.

---

## 5. Recommended Gate Closure Order

1. **Close Phase 00 (Docs)**:
   - Fix **F06** and **F10** (`07_Test_Acceptance.md`, `06_Build_Release.md`).
   - Have Owner define reference devices for `NFR02` and formally approve scope + risk register.
2. **Establish Verifiable Build (F03 / T01)**:
   - Initialize Git, commit baseline, add `sha256sum` to `.github/workflows/build-apk.yml`.
   - Build debug APK (CI or local JDK 17 / SDK 35 / Gradle 8.9) and record commit SHA, build log, and APK SHA-256 in `releases/`.
3. **Remediate POC Blockers Before Phase 01 Hardware Sign-Off**:
   - Fix **F01** (routing listener + immediate mute/pause/flush), **F02** (serialized session lifecycle + `startForeground` safety), **F04** (Android 15 insets + `dp`), and **F05** (`activeOutputId` matching).
   - Execute full hardware acceptance (`T01–T11` plus new `NFR01`/`NFR04` checks) and log evidence before Owner sign-off.

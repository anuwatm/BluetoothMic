# BlueMic PA — Independent Review Report (Phase 01 / R4 `0.1.3`)

> **Purpose**: Formal technical and documentation review of the BlueMic PA **R4 (`0.1.3` / `versionCode = 4`)** acoustic feasibility remediation candidate, including initial R4 findings (`R4-01`–`R4-05`), applied remediations, local build/synthetic verification evidence, and remaining Phase 00–01 gate blockers.

## Review Metadata

| Field | Value |
|---|---|
| **Project** | BlueMic PA (`com.bluemic.pa`, `v0.1.3` / `versionCode = 4` / R4) |
| **Base Commit** | `5657fbe` (`main`) + uncommitted R4 remediation working tree |
| **Reviewer** | AI Independent Reviewer (Static Audit + Local Build + Synthetic DSP Test) |
| **Review Date** | 2026-12-22 |
| **Permissions / Dependencies** | Unchanged (5 permissions, **no `INTERNET`**, zero external runtime dependencies) |
| **Synthetic DSP Test** | **PASS** — `non-aligned 253ms envelope echo (10.6 dB, delay=250ms, corr=0.96), 96-sample chunk trip, bit-exact bypass` |
| **Local Clean Debug Build** | **PASS** — `BUILD SUCCESSFUL in 2m 26s` (`app-debug.apk`, SHA-256 `1b1c42937c925339f9346bb2779405e0e41a25fb859d22e3cec6af799c2db7a6`) |
| **GitHub Actions CI (R4)** | **NOT RUN** (working tree not yet pushed) |
| **Hardware Tests (`T01–T17`, `ACOUSTIC_TEST_R4`)** | **NOT RUN** |
| **Static & Build Verdict** | **PASS AFTER REMEDIATION (`R4-01`–`R4-05` FIXED)** |
| **Phase 00 / 01 Gate Verdict** | **BLOCKED (PENDING OWNER APPROVAL, CI RUN & HARDWARE EVIDENCE)** |
| **Owner Decision** | `PENDING` |

---

## 1. Executive Summary

R4 (`0.1.3`) introduces experimental acoustic recapture protection (`AcousticDsp.kt`, opt-in Native AEC, envelope echo suppression, default-ON feedback gain protection, optional noise gate, diagnostics, and conservative defaults `gain=50%`, `volume=25%`) in response to the Owner's observation of repeated speech at 40 cm on `Vivo X200 Pro + Tranyoo T-B17`.

Initial inspection of the R4 candidate uncovered **1 Critical**, **3 High**, and **1 Medium** issues (`R4-01`–`R4-05`). All 5 issues were remediated, re-verified via Kotlin `2.0.21` synthetic DSP testing (`tests/AcousticDspTest.kt`), and verified via a clean Gradle `8.9` Android debug build + `aapt2` + `apksigner`.

**Gate reminder (`AGENTS.md`)**: Synthetic DSP tests and local debug compilation do **not** prove acoustic efficacy, zero local-speaker leakage, or latency compliance on real hardware. Phase 00 and Phase 01 remain **not closed** until Owner sign-off, CI artifact capture, and real hardware execution are completed.

---

## 2. Findings & Remediation Matrix (`R4-01`–`R4-05`)

| ID | Severity | Area | Initial Defect Found in R4 | Remediation Applied | Verification |
|---|---|---|---|---|---|
| **R4-01** | **Critical** | Audio Thread / Lock Contention (`FR02` / `T07`) | `MicService.kt` ran `AcousticDsp.process()` (96-lag search + `(50..1000 step 10).toList()` heap allocation + `diagnostics` string concat) **inside `synchronized(lock)`** on every read frame, blocking emergency `halt()`/`silence(s)` and UI `busy()`/`cancel()` | Moved `dsp.process()`, HPF/gain/clamp, and throttled `diagnostics` (250 ms) **outside `synchronized(lock)`** (`MicService.kt:150-189`); eliminated per-frame `List` allocations in `AcousticDsp.kt`; reset `diagnostics` on stop (`MicService.kt:211`) | Static trace + clean compile; runtime `T06`/`T07` pending |
| **R4-02** | **High** | DSP Math / Echo Detection (`ACOUSTIC_TEST_R4`) | Raw time-domain sample correlation (`x[i]*y[start+i]`) at coarse `10 ms` (`480`-sample) steps decorrelated real speech echoes whenever actual A2DP delay was not an exact multiple of `10.00 ms` (±0.1 ms), and raw PCM subtraction could not align phase | Replaced raw-sample 10 ms lag search with **10 ms RMS envelope Pearson correlation** (250 ms window, 50–1000 ms lag, zero allocations) + **sustained tonal loop guard** + **envelope echo ducking with double-talk preservation** (`AcousticDsp.kt:10-165`) | Synthetic test PASS on **non-aligned `253 ms`** delay (`corr=0.96`, `delay=250ms`, `10.6 dB` reduction); hardware `ACOUSTIC_TEST_R4` pending |
| **R4-03** | **High** | Non-Blocking Chunk Size Bug (`MicService` + `AcousticDsp`) | `AcousticDsp` gated updates on `n >= 240`, causing `feedbackProtect` and `echoSuppress` to stay permanently inactive on devices where `READ_NON_BLOCKING` returned `< 240` samples per call | Added internal 10 ms (`480`-sample) block accumulators in `AcousticDsp.reference()` and `AcousticDsp.process()` so behavior is invariant to read/write chunk sizes | Synthetic test PASS on **`96`-sample** chunk stream (`trip=true`); hardware `T04`/`ACOUSTIC_TEST_R4` pending |
| **R4-04** | **High** | Repo / Doc Regression & Scope Governance | Extracting R4 overwrote the full 6-section GitHub `README.md` (commit `5657fbe`) back to a 6-line R3 stub; `06_Build_Release.md`, `phases/README.md`, and `phases/01/TEST_REPORT.md` still referenced R3 / `0.1.2`; experimental Phase 04 anti-feedback entered Phase 01 without Owner approval | Restored full 6-section GitHub `README.md` updated to R4 (`0.1.3`) with updated Mermaid Architecture & ER-Diagram; aligned version references across `06_Build_Release.md`, `phases/README.md`, `phases/01/TEST_REPORT.md`, and `REMEDIATION_R4.md`; flagged Phase 01 scope addition for explicit Owner decision | Doc inspection + `MANIFEST.sha256` (`0 mismatches`); Owner approval pending |
| **R4-05** | **Medium** | UI State Desync & Accessibility (`04_UX_UI.md` / `T11`) | `delayLabel` hardcoded `"auto"` on Activity recreate even when `manualDelay > 0`; 4 new `Switch` controls lacked `minHeight = dp(48)`; delay `SeekBar` lacked `labelFor` and dynamic `contentDescription` | Initialized `delayLabel` from `MicService.manualDelay`, added `minHeight = dp(48)` on all 4 `Switch` widgets, and linked `labelFor` + dynamic `contentDescription` on `delayBar` (`MainActivity.kt:110-131`) | Static trace + clean compile; runtime `T11` pending |

---

## 3. Verification Evidence (Executed Locally)

### 3.1 Pure-Kotlin Synthetic DSP Test (`tests/AcousticDspTest.kt`)
- **Compiler / Runtime**: Kotlin `2.0.21` (`K2JVMCompiler`), JDK `17.0.19.10`
- **Scenarios Verified**:
  1. Speech-like modulated bursts delayed by **non-aligned `253 ms`** (`12,144` samples), auto delay search (`manualDelay = 0`)
  2. Small **`96`-sample** chunk streaming with `protect = true` sustained echo loop (`R4-03` regression)
  3. Bit-exact bypass (`suppress=false, protect=false, noiseGate=false`) on `[-32768, 0, 32767]`
- **Actual Output** (recorded in `tests/RESULT.txt`):
  ```text
  PASS: non-aligned 253ms envelope echo (10.6 dB, delay=250ms, corr=0.96), 96-sample chunk trip, bit-exact bypass
  ```
- **Limitation**: Synthetic offline test only; does **not** prove real-room acoustic echo reduction, speech intelligibility, or zero false trips on hardware.

### 3.2 Local Clean Debug Build & Binary Inspection
- **Command**: `gradle --no-daemon clean :app:assembleDebug --stacktrace` (Gradle `8.9`, JDK `17`, Android SDK `35`)
- **Result**: `BUILD SUCCESSFUL in 2m 26s` (`34 actionable tasks: 34 executed`)
- **APK**: `app/build/outputs/apk/debug/app-debug.apk`
  - **Size**: `2,423,169` bytes
  - **SHA-256**: `1b1c42937c925339f9346bb2779405e0e41a25fb859d22e3cec6af799c2db7a6`
- **`aapt2 dump badging` & `permissions` (`T12` / `NFR01` Static Check: PASS)**:
  - `package`: `com.bluemic.pa` • `versionCode='4'` • `versionName='0.1.3'`
  - `sdkVersion:'33'` • `targetSdkVersion:'35'` • `compileSdkVersion:'35'`
  - Permissions: `RECORD_AUDIO`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS` (**no `INTERNET`**)
- **`apksigner verify --verbose --print-certs` (`T01` Signature Check: PASS)**:
  - `Verifies` (APK Signature Scheme v2 = `true`, Signer #1 `CN=Android Debug`, RSA 2048-bit)

---

## 4. Residual Risks & Remaining Gate Blockers

1. **Owner Approval (Phase 00 — `phases/00/OWNER_APPROVAL.md`)**:
   - Confirm reference device pair(s) (e.g., `Vivo X200 Pro` + `Tranyoo T-B17` with exact OS/firmware/codec).
   - Explicitly approve (or reject) including experimental R4 acoustic protection in Phase 01 scope (originally Phase 04 per `08_Roadmap.md`).
   - Approve NFR02 (`≤150/200 ms`), NFR03 proposed thresholds, Gradle wrapper decision, and `T15–T17` test-harness scope (currently no `app/src/androidTest` harness exists).
2. **GitHub Actions CI Evidence (`T01` / `releases/v0.1.3/`)**:
   - Commit and push R4 changes to `main`, archive CI run artifacts (`BlueMic_PA_v0.1.3.apk`, `build.log`, `commit.txt`, `APK.sha256`, `permissions.txt`, `signature.txt`, `ci-run-id.txt`, `gradle-version.txt`) under `releases/v0.1.3/`.
3. **Hardware Acceptance (`phases/01/TEST_REPORT.md` & `phases/01/ACOUSTIC_TEST_R4.md`)**:
   - Execute real-device tests `T01–T13` (`T06B`), `T15–T17`, and the R4 acoustic feasibility matrix (bypass vs native AEC vs echo suppression vs feedback protection vs noise gate across `40 cm–5 m`).
   - Key technical risks remaining open until measured:
     - **R02 / T06**: OS AudioFlinger buffer leakage on A2DP disconnect.
     - **R01 / T09**: Real A2DP end-to-end acoustic latency vs `≤150/200 ms`.
     - **R03 / R4**: Envelope suppression / gain protection false-triggering on loud continuous speech or missing tonal howl, plus `sustainedLoopMs` interaction with loud continuous announcements.
     - **R06 / T07**: 60-minute screen-off CPU throttling without `WAKE_LOCK` permission.

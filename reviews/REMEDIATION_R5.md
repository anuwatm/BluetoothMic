# R5 UI Implementation Summary & Mapping (`0.1.4` / `versionCode = 5`)

> **Status**: Implementation candidate — local clean build & synthetic DSP checks pending verification below; CI run & real-device acceptance **NOT RUN**. Phase 00/01 remain **BLOCKED** pending Owner approval and hardware evidence.

## 1. Scope, Dependencies & Deviations
- **Scope Implemented**:
  - Full native Android Views 5-screen R5 UI matching `mockupUI/BlueMic_R5_UI_Complete_Kit.zip` (`IMPLEMENTATION.md`, `GEMINI_TASK.md`, `index.html`, `reference.png`): **Home (`ประกาศ`)**, **Devices (`อุปกรณ์`)**, **Effects (`ปรับเสียง`)**, **Settings (`ตั้งค่า`)**, and **Diagnostics (`สถานะระบบ`)**.
  - **Branding override applied**: User-facing display name is **`BlueMic`** (removed `"PA"`) across `AndroidManifest.xml` launcher label, header, Notification title, and Settings version info. Preserved `applicationId = "com.bluemic.pa"`, package names, `MicService`, `AcousticDsp`, and `bluemic://stop/{token}`.
  - **Icons**: Added 12 vector drawables (`res/drawable/ic_*.xml`) + adaptive vector launcher icon (`res/mipmap-anydpi-v26/ic_launcher*.xml` with foreground/background/monochrome layers inside safe zone). Zero emoji, zero raster text.
  - **Dark & Light Themes**: Full dark (`#090F1C`/`#141F31`/`#2563EB`) and light (`#EDF2F8`/`#FFFFFF`/`#1D4ED8`) palettes with system bar icon tinting (`WindowInsetsController`).
  - **Minimal Isolated `MicService.Snapshot`**: Added read-only `MicService.State` (`IDLE`, `STARTING`, `ACTIVE_VERIFIED`, `STOPPING`, `ERROR`) + `MicService.snapshot()` so `ON AIR` is **never** displayed from `running` alone prior to verified routing. Zero changes to `AcousticDsp.kt` or audio DSP/routing/watchdog/focus logic.
- **Dependencies & Permissions**: **Zero new Gradle dependencies**, **zero new permissions** (`AndroidManifest.xml` keeps exact 5 permissions; no `INTERNET`).
- **Deviations from `reference.png` (intentional per `IMPLEMENTATION.md` safety contract)**:
  - Removed fake iOS status bar, fake battery levels, fake Bluetooth device scanning/selection, fake signal quality, fake latency (`≈238 ms`), and fake test-tone button.
  - Added explicit `"แตะเพื่อสลับพูด (TalkBack PTT)"` accessible toggle button in PTT mode so physical pointer hold on the circular mic never conflicts with accessibility toggle.
  - Stored `uiLightTheme`/`uiMode`/`uiPreset`/`uiTab` in-memory + `savedInstanceState` (zero files written to app data dir, preserving `T13` `run-as` inventory).

## 2. UI-to-Service Binding Mapping Table

| Screen / Control | Service / System Binding | Notes / Guards |
|---|---|---|
| Top Header + Launcher + Notification | `"BlueMic"` | Branding override; internal IDs preserved |
| Persistent Emergency Stop Bar | `MicService.cancel(currentToken())` | Visible & enabled whenever `snap.busy` (even if disconnected or starting) |
| Bottom Navigation (`ประกาศ/อุปกรณ์/ปรับเสียง/ตั้งค่า`) | In-activity tab state | Auto-cancels active PTT on navigation |
| Home — Device Card | `AudioManager.GET_DEVICES_OUTPUTS` (`TYPE_BLUETOOTH_A2DP`) + `snap.activeOutputName` | Distinguishes detected A2DP vs verified active route |
| Home — Mode Selector (`ประกาศสด` / `กดเพื่อพูด`) | `uiMode` (`"LIVE"` / `"PTT"`) | Disabled while `snap.busy` |
| Home — 156dp Circular Mic | `startMic("LIVE"/"PTT")`, `MicService.cancel(heldToken)` | `ON AIR` + timer shown **only** when `snap.state == ACTIVE_VERIFIED`; PTT pointer DOWN/UP/CANCEL + auto-release on pause/stop/focus-loss/tab-switch |
| Home — Input Level Meter (`VuMeterView`) | `snap.level` (`0..100%`), `snap.clipping` | 24-segment Canvas meter; explicitly labeled `0–100%` (not calibrated dBFS) |
| Home & Effects — Gain / Output Sliders | `MicService.gain` (`0..2f`), `MicService.volume` (`0..1f`) | Live adjustable; never reset during 100 ms refresh |
| Home — 4 DSP Shortcuts / Effects — 4 Switches | `echoSuppress`, `feedbackProtect`, `noiseGate`, `nativeAec` | `nativeAec` disabled while `snap.busy` (applies next session); text + fill state (never color alone) |
| Devices — Output / Input Lists | `AudioManager.getDevices(...)` + `snap.activeOutputId`/`activeInputId` | Opens `Settings.ACTION_BLUETOOTH_SETTINGS`; no fake metrics |
| Effects — Presets (`PA Safe/Indoor/Outdoor/Custom`) | `50/25`, `60/35`, `80/50` (`echo/aec/gate=false`, `protect=true`, `delay=0`) | Idle-only (disabled while `snap.busy`) |
| Effects — Echo Delay | `MicService.manualDelay` (`0` = auto, `50..1000` step `10`) | Slider disabled in Auto mode |
| Settings — Theme / Reset / Diagnostics | `uiLightTheme`, `applyPreset(PA_SAFE)` (idle-only), Diagnostics nav | Thai default; no fake language switcher |
| Diagnostics — Telemetry | `MicService.snapshot()` (`state`, `mode`, `status`, `activeInputName/OutputName`, `level`, `clipping`, `aecState`, `diagnostics`) | Unknown acoustic latency explicitly marked unavailable (`T09`) |

## 3. Acceptance Checklist Status (All Hardware Items `NOT RUN`)
- Visual & responsive verification (`360/393/430dp`, landscape, large font, Dark/Light): **NOT RUN**
- TalkBack focus order, `≥48dp` targets, contrast, non-color status: **NOT RUN**
- Permission deny/grant, rapid start/stop, PTT cancel/background/navigation, BT disconnect/reconnect (no auto-restart), stale token, notification stop: **NOT RUN**
- R4 acoustic feasibility (`Vivo X200 Pro + Tranyoo T-B17`) & R3 safety regressions (`T01–T17`): **NOT RUN**
- CI build & `releases/v0.1.4/` archive: **PENDING**
- Independent review & Owner approval: **PENDING**

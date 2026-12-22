# BlueMic (`v0.1.4` / R5 UI Candidate)

> **สถานะโปรเจกต์**: **R5 UI & Acoustic Feasibility Candidate (ไม่ใช่ Release)**
> - **Phase 00 (เอกสาร & เกณฑ์ตรวจรับ)**: `CONDITIONAL` — รอ Owner อนุมัติใน [phases/00/OWNER_APPROVAL.md](phases/00/OWNER_APPROVAL.md)
> - **Phase 01 (POC Build & Hardware Acceptance)**: `BLOCKED` — ผ่าน static review, synthetic DSP test และ local clean debug build แล้ว แต่ยังรอ **GitHub Actions CI run** และ **Hardware Tests (`T01–T13`, `T15–T17`, `ACOUSTIC_TEST_R4`, R5 UI matrix)** ใน [phases/01/TEST_REPORT.md](phases/01/TEST_REPORT.md) และ [reviews/REMEDIATION_R5.md](reviews/REMEDIATION_R5.md)
> - **Phase 02–08**: ยังไม่เริ่ม / ยังไม่ได้รับอนุมัติ

---

## 1. รายละเอียดโปรเจกต์ (Project Overview)

**BlueMic PA** คือแอปพลิเคชัน Android (Kotlin / Native Views) แบบ **Offline 100%** ที่เปลี่ยนสมาร์ตโฟน Android 13+ ให้เป็น **ไมโครโฟนประกาศสาธารณะ (Public Address / PA)** โดยรับเสียงจากไมโครโฟนในตัวเครื่องแล้วส่งออกไปยังลำโพง **Bluetooth A2DP** แบบเรียลไทม์ เหมาะสำหรับร้านค้า โรงเรียน และงานกิจกรรมทั่วไป

### ขอบเขตการใช้งาน
- **รองรับใน V1 (POC / R4 Candidate)**:
  - โหมดประกาศต่อเนื่อง (**Live**) และกดค้างเพื่อประกาศ (**PTT** + ปุ่มสลับสำหรับ TalkBack)
  - ปรับ **Software Gain (0–200%, default 50%)**, **Output PCM Attenuation (0–100%, default 25%)**, และ **Audio Level Meter** พร้อม Peak Hold/Decay และตัวแจ้งเตือน **CLIP**
  - ประมวลผลเสียงพื้นฐาน: **1st-order High-Pass Filter (120 Hz)** และ **Hard Peak Clamp (±29000)**
  - **Experimental Acoustic Protection (`AcousticDsp.kt`)** *(ทดลองแก้เสียงพูดวนซ้ำ/เสียงหอน รอพิสูจน์บนเครื่องจริงและขออนุมัติ scope จาก Owner)*:
    - **Feedback Gain Protection** (default ON): ตรวจจับ loop ด้วย 10 ms RMS envelope Pearson correlation + sustained-loop guard พร้อมลด gain และตัดไมค์อัตโนมัติ (ต้องกดเริ่มใหม่เอง)
    - **Experimental Echo Suppression** (opt-in): envelope-based echo ducking พร้อมคงเสียงพูดตรง (double-talk) และตั้งค่า Echo Delay แบบ Auto (50–1000 ms) หรือ Manual
    - **Native AEC** (opt-in เริ่ม session ใหม่) และ **Noise Gate** (opt-in)
    - แสดงค่า **Diagnostics** (สถานะ AEC, estimate delay, correlation %, protection %) แบบ throttle ทุก 250 ms
  - ระบบป้องกันเส้นทางเสียง (Routing Guards): ตรวจสอบ `routedDevice` ก่อน unmute และระหว่างสตรีม, `OnRoutingChangedListener`, `AudioDeviceCallback` (ตรวจเฉพาะ device ID ที่ใช้งานอยู่), token-scoped cancellation, และ **Read/Write Watchdog (1000 ms)**
  - ทำงานเบื้องหลังผ่าน Foreground Service (`microphone|mediaPlayback`) พร้อมปุ่ม **หยุด** บน Notification (ผูก session token) และจัดการ **Audio Focus** (หยุดทันทีเมื่อเสีย Focus และไม่เปิดเองอัตโนมัติ)
  - รองรับ Android 13–15 (`minSdk 33`, `targetSdk 35`) รวม Edge-to-Edge WindowInsets และ touch target `≥ 48dp`
- **แผนในเวอร์ชันถัดไป (ยังไม่ implement ใน R4)**:
  - **V1 (หลัง POC)**: Adaptive notch / multi-tap AEC, เสียง Chime, Warm PTT stream, ตัวเลือกลำโพง
  - **V2**: คลังเสียงประกาศ, Thai TTS, ตั้งเวลาประกาศ
  - **V3**: Audio Mixer และ Diagnostics ขั้นสูง
- **ข้อจำกัดและข้อควรระวัง (Out of Scope & Safety)**:
  - **ไม่เหมาะกับระบบแจ้งเหตุฉุกเฉิน** ที่ต้องการการรับประกันความพร้อม 100% และไม่ใช่แอปคาราโอเกะ
  - การตั้ง `setPreferredDevice` บน Android เป็นคำร้องขอ (advisory) และอาจมี race กับ buffer ระดับ OS จึงยังไม่รับประกันเสียงรั่วเป็นศูนย์จนกว่าจะผ่านการทดสอบ `T06` บนเครื่องจริง
  - `AcousticDsp` เป็น heuristic protection เชิงทดลองใน RAM เท่านั้น ไม่ใช่ production AEC และไม่สามารถแทนระยะห่างทางกายภาพระหว่างไมค์กับลำโพงได้
  - PTT ใน R4 ยังเป็นแบบ cold start (อาจตัดต้นประโยค) และจะปฏิเสธคำสั่งเริ่มซ้ำระหว่างที่กำลัง cleanup
  - **คำแนะนำความปลอดภัย**: เริ่มใช้งานที่ระดับเสียงลำโพงเบา วางลำโพงให้ห่างและหันออกจากไมโครโฟนมือถือเพื่อป้องกันเสียงหอน

### การ Build และทดสอบเบื้องต้น
- **GitHub Actions CI**: อัปโหลดไฟล์ทั้งหมดที่ repository root รวม `.github/` แล้วรัน workflow [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml) (รัน `gradle --no-daemon clean :app:assembleDebug` พร้อมสร้าง `BlueMic_PA_v0.1.3.apk`, `build.log`, `commit.txt`, `APK.sha256`, `permissions.txt`, `signature.txt`, `ci-run-id.txt`, `gradle-version.txt`)
- **Local Build**: ใช้ **JDK 17**, **Android SDK 35**, และ **Gradle 8.9** (ยังไม่มี Gradle wrapper จนกว่า Owner อนุมัติ) รัน:
  ```bash
  gradle --no-daemon clean :app:assembleDebug --stacktrace
  ```
  ผลลัพธ์: `app/build/outputs/apk/debug/app-debug.apk`
- **Synthetic DSP Test**: ดูคำสั่งใน [tests/README.md](tests/README.md) *(ทดสอบเฉพาะคณิตศาสตร์ DSP จำลอง ไม่แทนการทดสอบเครื่องจริง)*
- **หมายเหตุ**: APK ใน `releases/legacy-v0.1.1/` เป็นไฟล์ประวัติเดิม **ไม่ใช่** บิลด์ของ R4 (`0.1.3`)

---

## 2. Diagram สถาปัตยกรรมระบบ (System Architecture)

### 2.1 Component & Audio Pipeline Architecture

```mermaid
flowchart LR
    subgraph UI["UI Layer (MainActivity)"]
        ACT["MainActivity
        Live / PTT / Emergency Stop
        Gain & Attenuation Sliders
        Acoustic Protection Toggles & Delay
        Level Meter + Diagnostics + WindowInsets"]
        BTSET["Android Bluetooth Settings"]
        ACT -. "Open Settings" .-> BTSET
    end

    subgraph CTRL["Control & Safety (MicService FGS)"]
        RES["Token Reservation &
        Session Lock (companion)"]
        FGS["Foreground Service
        microphone | mediaPlayback"]
        NOTIF["Notification Control
        STOP + bluemic://stop/token"]
        DEV["AudioDeviceCallback
        Active Output/Input ID"]
        FOCUS["AudioFocusRequest
        GAIN / GAIN_TRANSIENT"]
        ROUTE["OnRoutingChangedListener
        Rec & Track"]
    end

    subgraph ENGINE["Audio Engine Worker Thread (Outside Lock)"]
        MIC["Built-in Mic
        TYPE_BUILTIN_MIC + Optional Native AEC"]
        REC["AudioRecord
        48 kHz / Mono / 16-bit
        READ_NON_BLOCKING + 1s Watchdog"]
        ACDSP["AcousticDsp (Experimental)
        10 ms RMS Envelope Ring (2s RAM)
        Pearson Correlation + Loop Guard
        Echo Ducking + Noise Gate"]
        DSP["Core DSP
        1. HPF 120 Hz (1st-order)
        2. Software Gain (0-200%)
        3. Pre-Attenuation Peak & CLIP
        4. PCM Attenuation (0-100%)
        5. Hard Peak Clamp (±29000)"]
        TRK["AudioTrack (MODE_STREAM)
        USAGE_MEDIA / SPEECH
        WRITE_NON_BLOCKING + 1s Stall Guard"]
        SPK["Bluetooth Speaker
        TYPE_BLUETOOTH_A2DP"]
    end

    ACT -- "reserve() + startForegroundService(token)" --> RES
    ACT -- "cancel(token)" --> RES
    ACT -. "Poll 100ms (status/level/mode/clipping/diagnostics)" .-> RES
    RES --> FGS
    FGS --> NOTIF
    NOTIF -- "STOP (token)" --> RES
    FGS --> ENGINE

    MIC --> REC --> ACDSP --> DSP --> TRK --> SPK
    TRK -. "reference(accepted PCM writes)" .-> ACDSP
    ACDSP -. "trip -> halt()" .-> RES
    DEV -- "Active device removed -> halt & silence" --> TRK
    FOCUS -- "Focus loss -> halt & silence" --> TRK
    ROUTE -- "Unexpected route -> halt & silence" --> TRK
```

### 2.2 Session Lifecycle State Machine (R4 Implementation)

```mermaid
stateDiagram-v2
    [*] --> IDLE
    IDLE --> PENDING_RESERVE : reserve() returns token
    PENDING_RESERVE --> IDLE : startFailed() or cancelled before promotion
    PENDING_RESERVE --> ROUTE_VERIFY : onStartCommand() + startForeground() + Session created
    ROUTE_VERIFY --> LIVE_OR_PTT : routedDevice == (mic, a2dp) -> unmute (vol=1.0)
    ROUTE_VERIFY --> STOPPING : 2s deadline / cancel / focus or device error
    LIVE_OR_PTT --> STOPPING : cancel(token) / device removed / route changed / focus loss / watchdog / feedback trip
    STOPPING --> IDLE : mute + pause + flush + clear DSP + release AEC/Rec/Track + abandonFocus + stopSelf()
```

---

## 3. ER-Diagram (In-Memory Runtime Data Model)

> **หมายเหตุตามข้อกำหนดความเป็นส่วนตัว (NFR04)**: BlueMic PA V1 (`0.1.3`) **ไม่มีฐานข้อมูลถาวร (SQLite/Room)** และ **ไม่บันทึกไฟล์เสียงหรือ PCM ลงหน่วยความจำถาวร** — ER-Diagram ด้านล่างแสดงโครงสร้าง Entity และความสัมพันธ์ของสถานะที่ทำงานในหน่วยความจำ (In-Memory Runtime Model) ของซอร์สโค้ด R4 (ส่วนคลังเสียงและการตั้งเวลาแบบ persistent อยู่ในแผน V2 เท่านั้น)

```mermaid
erDiagram
    MAIN_ACTIVITY ||--o| MIC_SERVICE_STATE : "polls 100ms & controls"
    MIC_SERVICE_STATE ||--o| SESSION : "owns 0..1 active"
    SESSION ||--|| AUDIO_DEVICE : "selects 1 input mic"
    SESSION ||--|| AUDIO_DEVICE : "routes to 1 A2DP output"
    SESSION ||--|| AUDIO_PIPELINE : "runs on worker thread"
    AUDIO_PIPELINE ||--|| ACOUSTIC_DSP_STATE : "feeds mic & accepted ref"
    SESSION ||--|| AUDIO_FOCUS : "requests & abandons"
    SESSION ||--|| FGS_NOTIFICATION : "binds scoped stop token"

    MAIN_ACTIVITY {
        boolean held "PTT touch active"
        long heldToken "Reserved session token"
        boolean connectedA2dp "A2DP availability"
    }

    MIC_SERVICE_STATE {
        long sequence PK "Monotonic token seed"
        long pending "Reserved token awaiting promotion"
        boolean cancelled "Pre-promotion cancel flag"
        boolean running "Service streaming active"
        string mode "IDLE | LIVE | PTT | STOPPING"
        string status "Thai user-facing status/error"
        string diagnostics "Throttled 250ms AEC/DSP stats"
        int level "0..100 peak-hold meter"
        boolean clipping "500ms overload indicator"
        float gain "0.0..2.0 (default 0.5)"
        float volume "0.0..1.0 (default 0.25)"
        boolean nativeAec "Opt-in next session"
        boolean echoSuppress "Opt-in envelope ducking"
        boolean feedbackProtect "Default ON gain/trip guard"
        boolean noiseGate "Opt-in quiet floor gate"
        int manualDelay "0=auto or 50..1000 ms"
    }

    SESSION {
        long id PK "Unique session token"
        string mode "LIVE | PTT"
        boolean alive "Worker loop guard"
        boolean verified "Route verified before unmute"
        int input_device_id FK "Selected built-in mic ID"
        int output_device_id FK "Selected A2DP speaker ID"
    }

    AUDIO_DEVICE {
        int device_id PK "AudioDeviceInfo.id"
        int type "TYPE_BUILTIN_MIC | TYPE_BLUETOOTH_A2DP"
        string product_name "Device display name"
        string direction "INPUT | OUTPUT"
    }

    AUDIO_PIPELINE {
        int sample_rate "48000 Hz"
        string format "PCM_16BIT Mono"
        int frame_samples "480 samples (~10 ms)"
        int min_buffer_bytes "max(minBuf, 1920)"
        float hpf_cutoff_hz "120.0 Hz (1st-order RC)"
        float peak_clamp "29000.0"
        int route_deadline_ms "2000 ms"
        int read_watchdog_ms "1000 ms"
        int write_stall_ms "1000 ms"
    }

    ACOUSTIC_DSP_STATE {
        int history_blocks "200 x 10ms RMS ring (RAM only)"
        int corr_window "25 blocks (250 ms Pearson)"
        float correlation "0.0..1.0 peak envelope corr"
        int delayMs "50..1000 ms estimated/manual"
        float attenuation "0.05..1.0 combined protection"
        boolean trip "Stops session on sustained loop"
    }

    AUDIO_FOCUS {
        int gain_type "AUDIOFOCUS_GAIN | GAIN_TRANSIENT"
        int usage "USAGE_MEDIA"
        int content_type "CONTENT_TYPE_SPEECH"
        boolean granted "Must be REQUEST_GRANTED"
    }

    FGS_NOTIFICATION {
        string channel_id "mic"
        int notification_id "1"
        string stop_uri "bluemic://stop/{token}"
        boolean ongoing "true"
    }
```

---

## 4. โครงสร้างโปรเจกต์ (Project Structure)

```text
BlueMic_PA/
├── .github/
│   └── workflows/
│       └── build-apk.yml                # GitHub Actions CI: clean build, SHA-256, aapt2, apksigner (v0.1.3)
├── app/
│   ├── build.gradle.kts                 # Android module config (SDK 33..35, v0.1.3 / versionCode 4)
│   └── src/main/
│       ├── AndroidManifest.xml          # 5 permissions (ไม่มี INTERNET), FGS microphone|mediaPlayback
│       └── java/com/bluemic/pa/
│           ├── AcousticDsp.kt           # Experimental 10 ms envelope echo/feedback protection (RAM only)
│           ├── MainActivity.kt          # Native Views UI, Live/PTT, acoustic toggles, WindowInsets, TalkBack
│           └── MicService.kt            # FGS, token lock, routing guards, DSP loop, read/write watchdogs
├── docs/
│   ├── TEST_PLAN.md                     # สรุปแผนทดสอบ Phase 00/01
│   └── master/
│       ├── README.md                    # ดัชนีชุดเอกสาร Master
│       ├── 00_Project_Charter.md        # เป้าหมาย ขอบเขต และบทบาทผู้รับผิดชอบ
│       ├── 01_Requirements.md           # ข้อกำหนด FR01–FR08 และ NFR01–NFR04
│       ├── 02_Architecture.md           # Data flow, State machine, Routing และ Dependencies
│       ├── 03_Audio_Engine.md           # พารามิเตอร์เสียง, DSP, PTT และวิธีวัด Latency
│       ├── 04_UX_UI.md                  # องค์ประกอบหน้าจอ สถานะ และ Accessibility
│       ├── 05_Security_Privacy.md       # Permissions, ความปลอดภัยเสียง, ข้อมูล และ Supply chain
│       ├── 06_Build_Release.md          # แนวทาง Build, GitHub Actions และ Release gate
│       ├── 07_Test_Acceptance.md        # รายการทดสอบ T01–T17 และ R4 acoustic gate
│       ├── 08_Roadmap.md                # แผนงานและ Gate ตั้งแต่ Phase 00–08
│       ├── 09_Risk_Register.md          # ทะเบียนความเสี่ยง R01–R08 + R4 acoustic recapture risk
│       ├── 10_Baseline_Status.md        # สถานะ Baseline ปัจจุบัน (R4 / 0.1.3)
│       └── 11_Review_Handoff.md         # Checklist และแบบฟอร์ม Independent Review
├── phases/
│   ├── README.md                        # สรุปสถานะรวมทุก Phase
│   ├── 00/
│   │   └── OWNER_APPROVAL.md            # แบบฟอร์มอนุมัติปิด Phase 00 โดย Owner
│   └── 01/
│       ├── ACOUSTIC_TEST_R4.md          # แผนทดสอบเสียงสะท้อน/หอนสำหรับ R4 (Vivo X200 Pro + Tranyoo T-B17)
│       └── TEST_REPORT.md               # แบบฟอร์มบันทึกผลทดสอบจริง T01–T17 (Phase 01)
├── releases/
│   ├── README.md                        # แนวทางเก็บหลักฐาน Release/CI (สร้าง v0.1.3/ หลัง CI ผ่าน)
│   └── legacy-v0.1.1/                   # ไฟล์ APK ประวัติเดิม (แยกไว้ชัดเจน — ไม่ใช่ R4)
│       ├── README.md
│       ├── APK.sha256
│       └── app-debug.apk
├── reviews/
│   ├── README.md                        # แนวทางเก็บหลักฐาน Independent Review
│   ├── REVIEW_Phase00_01_R1.md          # รายงาน Independent Review รอบ R1 (F01–F10)
│   ├── REVIEW_Phase01_R4.md             # รายงาน Independent Review รอบ R4 (R4-01–R4-05 + การแก้ไข)
│   ├── REMEDIATION_R2.md                # ตารางการแก้ไขรอบ R2 (0.1.1)
│   ├── REMEDIATION_R3.md                # ตารางการแก้ไขรอบ R3 (0.1.2)
│   └── REMEDIATION_R4.md                # ตารางการแก้ไขรอบ R4 (0.1.3)
├── tests/
│   ├── AcousticDspTest.kt               # Pure-Kotlin synthetic DSP verification (non-aligned 253ms, 96-sample, bypass)
│   ├── README.md                        # วิธีรัน synthetic DSP test
│   └── RESULT.txt                       # ผลรัน synthetic test ล่าสุด
├── AGENTS.md                            # กฎการทำงานของ AI Agent และเงื่อนไขการปิด Gate
├── CHANGELOG.md                         # ประวัติการเปลี่ยนแปลง R1 → R2 → R3 → R4
├── MANIFEST.sha256                      # SHA-256 checksum ควบคุมความครบถ้วนของไฟล์ทั้งหมด
├── README.md                            # เอกสารหลักของ Repository (ไฟล์นี้)
├── build.gradle.kts                     # Root Gradle plugins (AGP 8.7.3, Kotlin 2.0.21)
├── settings.gradle.kts                  # Gradle settings (`BlueMicPA`, `:app`)
└── .gitignore                           # ละเว้น `.gradle/`, `**/build/`, `local.properties`, `.idea/`
```

---

## 5. รายละเอียดของไฟล์เอกสาร (Documentation Index)

### เอกสารระดับ Root & Governance
| ไฟล์ | วัตถุประสงค์ / รายละเอียด |
|---|---|
| [AGENTS.md](AGENTS.md) | กฎการทำงานเคร่งครัด: อ่านเอกสารก่อนแก้, ทำทีละ Phase, ห้ามอ้างผลทดสอบที่ไม่มีหลักฐาน, ห้ามเพิ่ม scope/permission โดยไม่ขออนุมัติ, ต้องมี Independent Reviewer + Owner อนุมัติก่อนปิด Gate |
| [CHANGELOG.md](CHANGELOG.md) | ประวัติเวอร์ชันจาก `0.1` (R1) → `0.1.1` (R2) → `0.1.2` (R3) → `0.1.3` (R4) |
| [MANIFEST.sha256](MANIFEST.sha256) | รายการค่า SHA-256 ของไฟล์ทั้งหมดในชุดเพื่อยืนยันความสมบูรณ์ของ baseline |
| [docs/TEST_PLAN.md](docs/TEST_PLAN.md) | สรุปแผนทดสอบระดับสูงของ Phase 00/01 และชี้ไปยังเกณฑ์ normative ใน `07_Test_Acceptance.md` |

### ชุด Master Documentation (`docs/master/`)
| ไฟล์ | วัตถุประสงค์ / รายละเอียด |
|---|---|
| [docs/master/README.md](docs/master/README.md) | ดัชนีรวมเอกสารชุด Master (เริ่มอ่านจาก `00` ตามลำดับ) |
| [00_Project_Charter.md](docs/master/00_Project_Charter.md) | เป้าหมายโครงการ, ขอบเขต V1–V3, และบทบาท Owner / Developer / Reviewer |
| [01_Requirements.md](docs/master/01_Requirements.md) | ข้อกำหนด Functional (`FR01–FR08`) และ Non-Functional (`NFR01–NFR04`) พร้อมเกณฑ์ตรวจรับ |
| [02_Architecture.md](docs/master/02_Architecture.md) | เส้นทางข้อมูลเสียง, State Machine, ข้อจำกัด Android Routing และรายการ Dependencies |
| [03_Audio_Engine.md](docs/master/03_Audio_Engine.md) | สเปก PCM/Buffer/HPF/Clamp, แผน DSP ขั้นสูง, Cold vs Warm PTT และวิธีวัด Acoustic Latency |
| [04_UX_UI.md](docs/master/04_UX_UI.md) | องค์ประกอบหน้าหลัก, สถานะ UI, เกณฑ์ Accessibility (`≥48dp`, TalkBack, Contrast) และแผนหน้าจออนาคต |
| [05_Security_Privacy.md](docs/master/05_Security_Privacy.md) | สิทธิ์การเข้าถึง (Permissions), แนวทางความปลอดภัยเสียงหอน, นโยบายข้อมูล (No recording in POC) และ Supply chain |
| [06_Build_Release.md](docs/master/06_Build_Release.md) | วิธี Build local/CI, รายการหลักฐาน R4 (`v0.1.3` APK, `APK.sha256`, `signature.txt`, `permissions.txt`) และ Release Gate |
| [07_Test_Acceptance.md](docs/master/07_Test_Acceptance.md) | กรณีทดสอบครบชุด `T01–T17` (รวม `T06B`) และอ้างอิง `ACOUSTIC_TEST_R4.md` |
| [08_Roadmap.md](docs/master/08_Roadmap.md) | แผนการพัฒนาและเกณฑ์ปิด Gate ตั้งแต่ Phase 00 ถึง Phase 08 |
| [09_Risk_Register.md](docs/master/09_Risk_Register.md) | ทะเบียนความเสี่ยง `R01–R08` และความเสี่ยง acoustic recapture ของ R4 |
| [10_Baseline_Status.md](docs/master/10_Baseline_Status.md) | สรุปสถานะ Baseline ปัจจุบันของ R4 (`0.1.3`) |
| [11_Review_Handoff.md](docs/master/11_Review_Handoff.md) | Checklist ของ Independent Reviewer, Template ผลตรวจ และกติกา Change Control |

### เอกสาร Gate, Review, Test และ Release Evidence
| ไฟล์ | วัตถุประสงค์ / รายละเอียด |
|---|---|
| [phases/README.md](phases/README.md) | สถานะล่าสุดของแต่ละ Phase (`00`: Conditional, `01`: Blocked, `02–08`: Not started) |
| [phases/00/OWNER_APPROVAL.md](phases/00/OWNER_APPROVAL.md) | แบบฟอร์มสำหรับ Owner กรอก Reference devices และลงนามอนุมัติปิด Phase 00 |
| [phases/01/TEST_REPORT.md](phases/01/TEST_REPORT.md) | แบบฟอร์มบันทึกผลทดสอบจริงรายข้อ (`T01–T13`, `T06B`, `T15–T17`) สำหรับ Phase 01 |
| [phases/01/ACOUSTIC_TEST_R4.md](phases/01/ACOUSTIC_TEST_R4.md) | แผนทดสอบแก้เสียงพูดวนซ้ำ/เสียงหอนบนเครื่องจริง (`Vivo X200 Pro + Tranyoo T-B17`, ระยะ 40 ซม.–5 ม.) |
| [reviews/README.md](reviews/README.md) | คู่มือการเก็บหลักฐาน Independent Review |
| [reviews/REVIEW_Phase00_01_R1.md](reviews/REVIEW_Phase00_01_R1.md) | รายงาน Independent Review รอบ R1 (`F01–F10`) |
| [reviews/REVIEW_Phase01_R4.md](reviews/REVIEW_Phase01_R4.md) | รายงาน Independent Review รอบ R4 (`R4-01–R4-05`, ผลการแก้ไข, Build & Synthetic Test Evidence) |
| [reviews/REMEDIATION_R2.md](reviews/REMEDIATION_R2.md) | สรุปการแก้ไขรอบ R2 (`0.1.1`) |
| [reviews/REMEDIATION_R3.md](reviews/REMEDIATION_R3.md) | สรุปการแก้ไขรอบ R3 (`0.1.2`) |
| [reviews/REMEDIATION_R4.md](reviews/REMEDIATION_R4.md) | สรุปการแก้ไขรอบ R4 (`0.1.3`) และ `R4-01–R4-05` |
| [tests/README.md](tests/README.md) / [tests/RESULT.txt](tests/RESULT.txt) | คำสั่งและผลรัน pure-Kotlin synthetic test ของ `AcousticDsp` |
| [releases/README.md](releases/README.md) | แนวทางเก็บ Release / CI Artifact (ต้องสร้าง `releases/v0.1.3/` จาก CI run ที่ผ่าน) |
| [releases/legacy-v0.1.1/README.md](releases/legacy-v0.1.1/README.md) | คำอธิบายแยกไฟล์ APK เก่า (`v0.1.1`) ออกจากเกณฑ์ตรวจรับ R4 |

---

## 6. Spec ความต้องการของโปรเจกต์ (Project Specifications & Requirements)

### 6.1 Technical & Build Specification
| รายการ | ค่าที่กำหนด (R4 / `0.1.3`) |
|---|---|
| **Application ID** | `com.bluemic.pa` |
| **Version** | `versionName = "0.1.3"` • `versionCode = 4` |
| **Android SDK** | `minSdk = 33` (Android 13) • `compileSdk = 35` • `targetSdk = 35` (Android 15) |
| **Language / UI** | Kotlin `2.0.21` • Native Android Views (Zero external UI/runtime dependencies) |
| **Build Toolchain** | AGP `8.7.3` • Gradle `8.9` • JDK `17` |
| **Audio Format** | `48,000 Hz` • `CHANNEL_IN_MONO` / `CHANNEL_OUT_MONO` • `ENCODING_PCM_16BIT` |
| **Buffer & Core DSP** | Frame `480 samples` (~10 ms) • Buffer `max(minBuffer, 1920 bytes)` • HPF `120 Hz` • Clamp `±29000` |
| **Experimental DSP** | 10 ms RMS envelope ring (`2000 ms` RAM only) • 250 ms Pearson correlation (50–1000 ms) • Sustained-loop guard • Envelope ducking + Noise Gate |
| **Watchdogs & Timeouts** | Route Verify Deadline `2000 ms` • Read Zero-Count Watchdog `1000 ms` • Write Stall Timeout `1000 ms` |

### 6.2 Permissions & Security Specification
| Permission / Attribute | วัตถุประสงค์ |
|---|---|
| `android.permission.RECORD_AUDIO` | รับเสียงจากไมโครโฟนในตัวเครื่อง (ขอแบบ runtime เมื่อเริ่มประกาศ) |
| `android.permission.FOREGROUND_SERVICE` | รันบริการประกาศเสียงต่อเนื่องเมื่อปิดหน้าจอหรือสลับแอป |
| `android.permission.FOREGROUND_SERVICE_MICROPHONE` | ประกาศประเภท FGS สำหรับการใช้งานไมโครโฟน (Android 14+) |
| `android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK` | ประกาศประเภท FGS สำหรับการส่งเสียงออกลำโพง A2DP (Android 14+) |
| `android.permission.POST_NOTIFICATIONS` | แสดง Notification สถานะการทำงานพร้อมปุ่ม **หยุด** (Android 13+) |
| **ไม่มี `INTERNET`** | บังคับ Offline 100% (ตรวจอัตโนมัติใน CI ด้วย `aapt2 dump permissions`) |
| `allowBackup="false"` & `MicService exported="false"` | ป้องกันการสำรองข้อมูล/การสั่งงาน Service จากแอปภายนอก |

### 6.3 Functional & Non-Functional Requirements Traceability
| ID | ประเภท | ความต้องการหลัก | เกณฑ์ตรวจรับ / เป้าหมาย | Test Mapping |
|---|---|---|---|---|
| **FR01** | Functional | รับเสียงจาก Built-in Mic | ตรวจ `routedDevice` จริงขณะสตรีม + Read Watchdog | `T04`, `T15` |
| **FR02** | Functional | ส่งเสียงออก Bluetooth A2DP เท่านั้น | ไม่ส่งออกลำโพงเครื่องเมื่อไม่มี A2DP และไม่พบเสียงรั่วเมื่อถอด Bluetooth | `T03`, `T04`, `T06`, `T06B` |
| **FR03** | Functional | โหมด Live และ PTT | Start/Stop/Cancel, TalkBack, Rapid 30 รอบไม่ค้าง/ไม่ชนกัน/ไม่เกิด FGS crash | `T05`, `T16`, `T17` |
| **FR04** | Functional | Gain 0–200%, Attenuation 0–100%, Meter | ทดสอบค่าขอบ, Meter แยกจาก Attenuation, แสดง CLIP hold | `T10` |
| **FR05** | Functional | ทำงานเบื้องหลัง (Background) | ปิดหน้าจอ 60 นาทีต่อเนื่อง และหยุดได้จาก Notification | `T07`, `T08`, `T15` |
| **FR06** | Functional | จัดการ Audio Focus | หยุดทันทีเมื่อสายเข้า/เสีย Focus และ **ไม่เปิดเองอัตโนมัติ** หลังจบสายหรือ reconnect | `T08` |
| **FR07** | Functional | DSP พื้นฐาน | High-pass 120 Hz + Peak clamp ±29000 ไม่มี overflow | `T10` |
| **FR08** | Functional (V1 Post-POC / R4 Exp) | Anti-feedback และ Chime | R4 ทดลอง acoustic protection (รอ Owner อนุมัติ scope + `ACOUSTIC_TEST_R4`); Chime อยู่นอก POC | `T14`, `ACOUSTIC_TEST_R4` |
| **NFR01** | Non-Functional | Offline 100% | ไม่มี `INTERNET` permission ใน APK และใช้งานได้ขณะออฟไลน์ | `T12` |
| **NFR02** | Non-Functional | Latency ต่ำใช้งานประกาศได้ | เป้าหมาย `median ≤ 150 ms`, `p95 ≤ 200 ms` วัดจริง 20 ครั้ง/คู่บนอุปกรณ์อ้างอิง *(รอ Owner ระบุคู่ทดสอบ)* | `T09` |
| **NFR03** | Non-Functional | เสถียรภาพระยะยาว | รัน 60 นาทีไม่ crash/ANR; บันทึก dropout, อุณหภูมิ, แบตเตอรี่ *(เกณฑ์ proposed รอ Owner อนุมัติ)* | `T07` |
| **NFR04** | Non-Functional | ความเป็นส่วนตัว (Privacy) | ไม่บันทึก PCM หรือไฟล์เสียงลงเครื่อง และไม่ log PCM ลง logcat | `T13` |

### 6.4 Roadmap & Gate Overview
| Phase | เป้าหมายหลัก | เงื่อนไขปิด Gate | สถานะปัจจุบัน |
|---|---|---|---|
| **00** | เอกสาร Charter, Requirements, Risks | Independent Review + Owner Approval | `CONDITIONAL` |
| **01** | POC Build, Routing Safety, Acoustic Latency & Feasibility | CI Evidence + `T01–T13` (รวม `T06B`), `T15–T17`, `ACOUSTIC_TEST_R4` + Owner Approval | `BLOCKED` |
| **02** | Lifecycle, Warm PTT, Route Hardening | Regression & Disconnect Tests | Not Started |
| **03** | Production UX/UI | Usability & Accessibility | Not Started |
| **04** | DSP, Anti-feedback, Preset | A/B Speech & Feedback Tests | Not Started |
| **05** | Chime, Voice Library, Thai TTS | Feature Acceptance & Privacy *(Library/TTS อาจเลื่อนไป V2)* | Not Started |
| **06** | Background & Long-Run Stability | Soak Tests & Focus Loss | Not Started |
| **07** | Device Compatibility Matrix | Multi-Device & Release Candidate | Not Started |
| **08** | Production Release | Signed Release APK + Owner Approval | Not Started |

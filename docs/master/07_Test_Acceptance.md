# BlueMic PA — 07 Test Acceptance

Version 0.1 | 22 ธันวาคม 2569 | Draft / Pending approval

| ID | ขั้นตอน | ผลที่ต้องได้ |
|---|---|---|
| T01 | Build clean และ install Android13 | APK ติดตั้งได้ |
| T02 | ปฏิเสธ/อนุญาต mic | ไม่ crash; เริ่มใหม่ได้ |
| T03 | ไม่ต่อ A2DP แล้ว start | ไม่ส่งเสียง local |
| T04 | ต่อ speaker และพูด | actual mic และ output ตรง; เสียงชัด |
| T05 | PTT release/cancel, rapid start/stop 30 รอบ | ไม่ค้าง ไม่เปิดเอง |
| T06 | ถอด Bluetooth ระหว่างพูด 10 รอบ | หยุด; ตรวจเสียงรั่วด้วย recorder |
| T07 | ปิดหน้าจอ 60 นาที | ไม่ crash/ANR; บันทึก dropout |
| T08 | สายเข้า/focus loss/notification stop | หยุดอย่างปลอดภัย |
| T09 | วัด latency 20 ครั้งต่อคู่ | รายงาน median/p95 เทียบ NFR02 |
| T10 | Gain min/max, เสียงดังและเสียงเบา | ไม่มี overflow; ประเมิน clipping |
| T11 | Android14/15 และ speaker ต่างรุ่น | บันทึกผลแยก ไม่อนุมาน compatibility |
## หลักฐาน
ทุก test ต้องระบุ commit, APK hash, รุ่นมือถือ/OS, speaker, ขั้นตอน, expected/actual, log, ผู้ทดสอบ, PASS/FAIL/BLOCKED. ทุก test ยัง NOT RUN. FR02/T06 เป็น blocker หากพบเสียงรั่วที่ไม่ยอมรับได้.

## R2 traceability additions (all NOT RUN)
- T01: clean CI build, commit, APK SHA256, install evidence.
- T03: no A2DP, disabled controls, no local output.
- T05: 30 rapid Live/PTT cycles each API 33–35, release/cancel, TalkBack click, rotation, no overlap or FGS exception.
- T06: 10 disconnects mid-word, external recorder at phone speaker, zero detectable voice leakage; T06B disconnect unrelated A2DP, active stream continues.
- T07: 60 min, zero crash/ANR; proposed zero audible dropouts >100 ms and no severe thermal status; owner approval pending.
- T08: focus loss/call/notification stop; after call or reconnect verify no automatic resume.
- T09: 20 acoustic measurements per approved pair; median ≤150 ms, p95 ≤200 ms; record raw values. Reference phone model/OS and speaker model/firmware TBD by Owner; no threshold relaxation.
- T10: gain 0/100/200%, attenuation 0/50/100%, meter independent of attenuation, clipping indicator/hold, HPF 120 Hz response with calibrated tones, no overflow.
- T11: API 34/35 insets, cutout, gesture/3-button navigation, 48dp targets, rotation.
- T12 (NFR01): aapt2 dump permissions on APK, no INTERNET; offline live test.
- T13 (NFR04): debug run-as inventory before/after streaming and logcat inspection; no PCM/audio files or PCM logs.
- T14 (FR08, future): anti-feedback safety and chime intelligibility; outside POC.

Mapping: FR01 T04; FR02 T03/T04/T06/T06B; FR03 T05; FR04 T10; FR05 T07/T08; FR06 T08; FR07 T10; FR08 T14; NFR01 T12; NFR02 T09; NFR03 T07; NFR04 T13.

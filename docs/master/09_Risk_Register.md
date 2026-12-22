# BlueMic PA — 09 Risk Register

Version 0.1 | 22 ธันวาคม 2569 | Draft / Pending approval

| ID | ความเสี่ยง | ระดับ | Mitigation |
|---|---|---|---|
| R01 | A2DP latency สูง | สูง | วัดจริงก่อนลงทุน DSP |
| R02 | เสียงรั่ว local เมื่อ route เปลี่ยน | สูง | mute, listener, flush, external test |
| R03 | เสียงหอน | สูง | gain ต่ำ, ระยะห่าง, notch ทดลอง |
| R04 | PTT ตัดต้นประโยค | สูง | warm session, readiness indicator |
| R05 | worker เก่า/ใหม่ชนกัน | สูง | serialized session lifecycle |
| R06 | OS จำกัด background | กลาง | FGS, focus, test SDK33–35 |
| R07 | build ยังไม่ยืนยัน | สูง | CI และเก็บ log |
| R08 | เลือก A2DP ตัวแรกผิด | กลาง | device picker และ route verification |
ทุกความเสี่ยงยัง OPEN; Owner รับ residual risk ก่อน release.

R4 acoustic recapture risk: high; heuristic suppression may distort speech or miss feedback. See phases/01/ACOUSTIC_TEST_R4.md.

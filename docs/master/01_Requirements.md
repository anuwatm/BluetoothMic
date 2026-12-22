# BlueMic PA — 01 Requirements

Version 0.1 | 22 ธันวาคม 2569 | Draft / Pending approval

| ID | Requirement | เกณฑ์ตรวจรับ |
|---|---|---|
| FR01 | รับเสียง built-in mic | ตรวจ routedDevice ขณะ stream |
| FR02 | ส่ง A2DP เท่านั้น | ทดสอบจริงและ disconnect ไม่มีเสียงรั่วที่ตรวจพบ |
| FR03 | Live / PTT | start stop และ cancel ทำงาน; ทดสอบกดเร็ว |
| FR04 | Gain 0–200%, attenuation 0–100% | ทดสอบค่าขอบและ meter |
| FR05 | Background | ปิดหน้าจอ 60 นาที; notification stop |
| FR06 | Audio focus | หยุดเมื่อเสีย focus ไม่เปิดเอง |
| FR07 | DSP | high-pass และ peak clamp; ตรวจ clipping |
| FR08 | Anti-feedback, chime | แผน V1 หลัง POC; ทดสอบความปลอดภัยและ intelligibility |
| NFR01 | Offline | ไม่มี INTERNET permission |
| NFR02 | Latency | เป้าหมาย median ≤150 ms, p95 ≤200 ms บนชุดอุปกรณ์อ้างอิง; ไม่รับประกันทุกเครื่อง |
| NFR03 | Stability | 60 นาทีไม่ crash/ANR; บันทึก dropout และแบตเตอรี่ |
| NFR04 | Privacy | ไม่เก็บ PCM หรือเสียงลงไฟล์โดยค่าเริ่มต้น |


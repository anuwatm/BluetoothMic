# BlueMic PA — 02 Architecture

Version 0.1 | 22 ธันวาคม 2569 | Draft / Pending approval

## Data flow
Built-in mic → AudioRecord → PCM mono 48 kHz/16 bit → HPF → gain → attenuation → peak clamp → AudioTrack → Android media routing → A2DP.
MainActivity ควบคุม MicService; service ถือ audio focus, notification, worker และ device callback. ปัจจุบันใช้ static volatile state; เป้าหมายถัดไปใช้ session controller และ observable state.
## State machine (เป้าหมาย)
IDLE → STARTING → ROUTE_VERIFY → LIVE → STOPPING → IDLE; ทุก error → STOPPING → ERROR. ใช้ session ID ป้องกัน worker เก่าปิด session ใหม่; serialize start/stop; ไม่เริ่มใหม่เองเมื่อ reconnect.
## Routing
setPreferredDevice เป็นคำขอ ไม่ใช่การรับประกัน; ตรวจ actual route ก่อน unmute และระหว่าง stream. เพิ่ม routing listener และ mute/flush เมื่อเปลี่ยน route; ยังมี race และ buffer ที่ OS ควบคุม จึงต้องวัดเสียงรั่วจริง.
## Dependencies
Kotlin 2.0.21, AGP 8.7.3, Gradle 8.9, JDK17, min33/compile35/target35; Native Views ปัจจุบัน. ไม่เพิ่ม dependency โดยไม่มีเหตุผลและ review.

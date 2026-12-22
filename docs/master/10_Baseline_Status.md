# BlueMic PA — 10 Baseline Status

Version 0.1 | 22 ธันวาคม 2569 | Draft / Pending approval

## ตรวจจาก Source Code baseline
มี MainActivity, MicService, manifest, Gradle และ GitHub workflow. Implemented but unverified: live/PTT, gain, attenuation, meter, HPF, hard clamp, FGS, focus, disconnect callback, notification stop. ไม่มี adaptive anti-feedback, NS, AGC, chime, recording, TTS, scheduler หรือ device picker.
## ข้อบกพร่องที่ต้องตรวจ
PTT cold start; rapid stop/start และ worker cleanup; callback หยุดเมื่อ A2DP ใด ๆ หลุด; route polling ไม่รับประกันไม่มีเสียงรั่ว; slider state อาจไม่ตรงเมื่อเปิด Activity ใหม่; ไม่มีผล build หรือ latency. รายการนี้เป็น static assessment ไม่ใช่ผล runtime.
## Gate status
Phase00 draft; Phase01 source draft; Build NOT VERIFIED; Hardware NOT RUN; Release BLOCKED.

## R2 superseding status
R1 issues above are historical; R2 candidate changes and residual risks are tracked in reviews/REMEDIATION_R2.md. All runtime tests NOT RUN; build NOT VERIFIED.

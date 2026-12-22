# BlueMic PA — 03 Audio Engine

Version 0.1 | 22 ธันวาคม 2569 | Draft / Pending approval

## Baseline
480 samples = 10 ms ที่ 48 kHz; buffer จริง max(minBuffer,1920 bytes). Block duration ไม่ใช่ end-to-end latency. HPF 120 Hz แบบ first-order; clamp ±29000 ไม่ใช่ compressor หรือ adaptive limiter. Output slider ลด PCM ไม่ใช่ system volume.
## เป้าหมาย DSP
HPF 100–180 Hz, speech EQ 1–4 kHz, noise suppression, AGC แบบจำกัด gain, compressor, limiter และ adaptive notch เป็นงานทดลองแยกกัน. หลีกเลี่ยงการเปิด AGC ที่เพิ่ม feedback โดยไม่มีการทดสอบ. AEC ของ Android อาจไม่เหมาะกับ A2DP.
## PTT
POC cold start อาจตัดพยางค์แรก; รุ่นถัดไป warm stream แบบ explicit armed session, mute เมื่อปล่อย, clear buffer ตามความเหมาะสม; แสดงสถานะไมค์และหยุด session ได้ตลอด.
## Measurement
ใช้เครื่องบันทึกภายนอกจับเสียง impulse ต้นทางและเสียงลำโพง วัดอย่างน้อย 20 ครั้งต่อคู่เครื่อง รายงาน median/p95/max พร้อมรุ่นและ codec หากทราบ. ไม่ใช้ขนาด buffer แทนผลวัดจริง.

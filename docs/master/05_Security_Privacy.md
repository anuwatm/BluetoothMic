# BlueMic PA — 05 Security Privacy

Version 0.1 | 22 ธันวาคม 2569 | Draft / Pending approval

## Permissions
RECORD_AUDIO ขอเมื่อผู้ใช้เริ่ม; POST_NOTIFICATIONS ขอเพื่อแสดง control; foreground service microphone/mediaPlayback ตาม SDK. ไม่ขอ INTERNET. ตรวจข้อกำหนด Android 14/15 และการเริ่ม service จากหน้าจอที่มองเห็น.
## Safety
เริ่มเสียงเบา วางลำโพงห่างและหันออกจากไมค์; หยุดทันทีเมื่อเสียงหอน. ไม่ใช้กับระบบฉุกเฉินที่ต้องรับประกันการส่งเสียง. ห้าม auto-unmute หลัง reconnect.
## Data
ไม่มีการบันทึกเสียงใน POC; log เฉพาะ metadata ที่จำเป็น ไม่บันทึก PCM หรือ secrets. V2 recording ต้องมี consent, delete/export และ retention policy.
## Supply chain
ตรวจ dependency และ GitHub Actions; ไม่ commit signing key/token; debug APK ใช้ทดสอบเท่านั้น. Production signing และ privacy review เป็น gate แยก.

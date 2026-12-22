# BlueMic PA — 06 Build Release

Version 0.1 | 22 ธันวาคม 2569 | Draft / Pending approval

## Local build
เปิด root ใน Android Studio, SDK35/JDK17/Gradle8.9; `gradle :app:assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`. ไม่มี wrapper; ใช้ Gradle 8.9 ที่ CI กำหนดไว้จนกว่า Owner อนุมัติ wrapper.
## GitHub Actions
นำไฟล์จาก Unified R3 ขึ้น repository รวม `.github/workflows/build-apk.yml`; Actions → เลือก workflow → Run workflow หรือ push ตาม trigger. ดาวน์โหลด artifact เมื่อ success; แตก ZIP ก่อนติดตั้ง. เก็บ commit SHA, build log และ SHA256 ของ APK.
## Release gate
Build success ไม่เท่ากับ hardware acceptance. Debug APK สำหรับทดสอบ; release ต้องกำหนด signing, versionCode, regression และ rollback. ไม่เผยแพร่ APK ที่ไม่ผ่าน gate.

## R4 evidence
Use Unified R4 (`0.1.3`, `versionCode 4`) at repository root. CI clean build produces `BlueMic_PA_v0.1.3.apk`, `build.log`, `commit.txt`, `APK.sha256`, `permissions.txt`, `signature.txt`, `ci-run-id.txt`, `gradle-version.txt`. Archive successful artifact under `releases/v0.1.3/` after build. Historical `v0.1.1` is not proof. Wrapper remains pending Owner decision.

# BlueMic PA — 11 Review Handoff

Version 0.1 | 22 ธันวาคม 2569 | Draft / Pending approval

## Reviewer checklist
ตรวจ traceability FR/NFR → test; ตรวจ permissions, routing, race, buffer, focus, UI state; ตรวจ CI build log และ APK hash; ตรวจ hardware evidence. แยก Critical/High/Medium/Low และระบุไฟล์/บรรทัด/วิธี reproduce.
## Review result template
Reviewer: TBD | Commit: TBD | Date: TBD | Verdict: NOT REVIEWED. Findings: ID / severity / evidence / remediation / retest. Owner decision: PENDING. ห้ามลง PASS โดยไม่มีหลักฐาน.
## Change control
ทุกการแก้ scope, dependency, permission หรือ acceptance threshold ต้องบันทึกเหตุผลและ Owner approval; remediation ต้องมี diff และ regression test.

# R3 remediation / independent review handoff
Baseline: owner BlueMic_PA.zip, HEAD 8eb701d888e6eecf2491b7ddeeaa3b23a2ac6d56. Candidate 0.1.2, versionCode 3.
| Finding | Change | Evidence still required |
|---|---|---|
| R3-F01 | MicService read watchdog 1000 ms on zero reads | T15 |
| R3-F02 | Activity catches SecurityException/IllegalStateException; service promotion catches RuntimeException | T16, Android FGS timing |
| R3-F03 | Process-wide reservation, token-scoped cancel, pending cancellation before promotion, no queued restart, notification token | T05/T17 |
| R3-F04 | Clean CI, signature check, run ID, Gradle version, historical APK separated | Actual successful CI run, provenance, install |
| R3-F05 | Current baseline, phase forms, test mapping | Reviewer and Owner approval |
| R3-F06 | Export tracked source and legacy APK only; no caches or .git config; Git history via bundle | Verify manifest and bundle |

Residual risks: Android may reroute before callback; zero leakage not guaranteed. Cold PTT, busy requests rejected rather than queued; service start delivery and platform FGS failure paths require device tests. Watchdog cannot interrupt a native call that never returns. No wrapper added pending owner approval. No scope/permission/latency threshold change. No Android SDK/Gradle available here; no compile or runtime evidence. Historical APK not R3. Reviewer: recheck F01–F10 and R3-F01–F06, regressions and gate status separately. Do not close either phase without required evidence and approvals.

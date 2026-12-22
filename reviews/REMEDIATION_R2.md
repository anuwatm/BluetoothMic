# R2 remediation — candidate, not accepted

| Finding | Change | Remaining evidence |
|---|---|---|
| F01 | Session-owned track/record, routing listeners, mute/pause/flush, nonblocking I/O | T06; Android routing is asynchronous, zero leakage not guaranteed |
| F02 | Global session lock, identity guard, cleanup before new session, STOP command rather than stopService | T05; cold PTT remains, rapid commands may be ignored during cleanup |
| F03 | CI build log, commit, SHA256, manifest permissions | GitHub commit and CI run pending; wrapper absent pending approval |
| F04 | Insets and dp touch targets | T11 |
| F05 | Match active device IDs | T06B |
| F06 | Expanded traceability and test criteria | Owner reference pair and threshold approval |
| F07 | Connection gating, mode-aware PTT, accessible toggle action | T03/T05 TalkBack and lifecycle verification |
| F08 | Restore sliders, numeric labels, pre-attenuation peak and clip hold | T10 |
| F09 | Mode-specific focus, preserve stop reason | T07/T08 |
| F10 | Remove stale ZIP, Android 13+, screen flag only active | UI/doc review |
| R2-1 | Add route deadline and 1s write-stall timeout inside nonblocking write loop | T05/T06/T07 |
| R2-2 | Guard `stopMic()` against idle/background `startService()` with expiring `pendingStartAt` + `runCatching` | T05/T08 `onStop()` |
| R2-3 | Restore Thai error messages and error codes on all `MicService` `check(...)` calls | T02/T04/T08 |
| R2-4 | Mode-accurate Live button text, single A2DP query per tick, TalkBack `labelFor`/`contentDescription`, time-based meter decay, single `setVolume(1f)` on route verify | T05/T10/T11 |
| R2-5 | Sync `README.md` to v0.1.1/R2, upload `dist/build.log` on CI failure, remove duplicate `reviews/REVIEW_Phase00_01.md` | CI / Doc review |

No finding is formally closed. No APK, compile log or hardware result exists. Independent review and Owner approval pending. Reference devices must be supplied by Owner. R2 changes are static implementation candidates, not a guarantee of audio safety. Test at low volume with speaker away from microphone.

Historical record only: owner archive subsequently contained Git and v0.1.1 APK; see R3 report for current status.

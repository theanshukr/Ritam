# RITAM — End-to-End Pipeline Verification (Phases 1–4)

All 7 end-to-end scenarios (A–G) were executed in `Phases1To4EndToEndScenariosTest` (`cd backend-java && mvn -B test`, **16/16 passed**):
- **Scenario A:** Full pipeline from project creation -> boundary approval -> satellite discovery (`SENTINEL_2`) -> imagery acquisition & raster asset storage -> baseline generation -> baseline approval.
- **Scenario B:** Out-of-bounds coordinates rejected with `400 Bad Request`.
- **Scenario C:** Bowtie self-intersecting polygon marked `INVALID` and blocked from submission.
- **Scenario D:** Insufficient historical imagery marks baseline `INCOMPLETE` / `INSUFFICIENT_IMAGERY` and blocks approval.
- **Scenario E:** Satellite acquisition failure persists `FAILED` job state + error message, and retry increments `attemptCount=2` and succeeds (`PROCESSED`).
- **Scenario F:** Non-AUTHORITY user from another organization (`RivalE2E`) receives `403 Forbidden` on satellite observations and spatial baselines.
- **Scenario G:** `DEVELOPER` receives `403 Forbidden` on official boundary and baseline approval endpoints; `AUTHORITY` succeeds (`200 OK`).

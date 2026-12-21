# RITAM — Phase 4 Provider Integration

- **Credentials:** Configured via `SENTINEL_CLIENT_ID` and `SENTINEL_CLIENT_SECRET` (never hardcoded).
- **OAuth2 Token & Retries:** `HttpCopernicusClient` caches CDSE bearer tokens and retries `429`/`5xx` responses with exponential backoff.
- **Deduplication:** `SatelliteObservationRepository.findByProjectIdAndSceneIdAndMission` prevents duplicate scene rows; `SatelliteAcquisitionService` prevents duplicate active jobs (`QUEUED`, `DOWNLOADING`, `PROCESSING`, `PROCESSED`) while allowing safe retry of `FAILED` jobs.

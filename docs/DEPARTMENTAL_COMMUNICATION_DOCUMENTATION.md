# RITAM — Departmental Communication & Notification System

Provides tenant-isolated `Department` and `DepartmentOfficer` directories, a governed communication workflow (`DRAFT` -> `PENDING_APPROVAL` -> `APPROVED` -> `DISPATCHED` -> `ACKNOWLEDGED` / `RESPONSE_RECEIVED`), channel abstraction (`IN_APP` + `OFFICIAL_LETTER_PDF`), downloadable official PDF letters, and deduplicated `NotificationEvent`s triggered automatically on Phase 8 authority decisions and dispatches.

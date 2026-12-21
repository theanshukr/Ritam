# RITAM — Environmental Digital Twin Architecture

`DigitalTwinService` aggregates authoritative Phase 1–9 records on demand without duplicating source tables, persisting only registered `LifecycleEvent`s and `DigitalTwinSnapshot`s (`V11`). Missing tender/procurement records are surfaced honestly as `NOT_AVAILABLE` until registered via `/api/v1/digital-twin/projects/{projectId}/lifecycle-events`.

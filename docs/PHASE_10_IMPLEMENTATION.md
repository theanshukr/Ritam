# RITAM — Phase 10: Environmental Digital Twin

Phase 10 aggregates Phases 1–9 into a unified, data-driven Environmental Digital Twin with a synchronized 2-track Tender & Environmental Lifecycle Graph, NDVI time-series analytics, and point-in-time snapshots.

## Implemented Components
- **Migration:** `V11__phase10_environmental_digital_twin.sql` (`lifecycle_events`, `digital_twin_snapshots`)
- **Backend:** `DigitalTwinService`, `DigitalTwinController`, `DigitalTwinDtos`
- **Frontend:** `DigitalTwinView.jsx` (2-track interactive lifecycle graph, filters, zoom, node detail drawer, phase deep-linking, tender milestone registration, NDVI chart)

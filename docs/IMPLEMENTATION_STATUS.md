# RITAM — Spring Boot Implementation Status

| Module | Classification | Notes |
|---|---|---|
| **Auth, JWT, RBAC & Multi-Tenancy** | **COMPLETED** | BCrypt, HS256 JWT, refresh token rotation, logout, `/me`, org isolation |
| **Projects & PostGIS** | **COMPLETED** | `MultiPolygon` `SRID=4326`, GeoJSON I/O, native PostGIS `ST_Area` geodetic hectares |
| **Environmental Baselines** | **COMPLETED** | Historical baselines with spatial geometry, NDVI stats, and responsible user |
| **Environmental Obligations** | **COMPLETED** | 8 categories, configurable JSON compliance criteria, status lifecycle |
| **Copernicus Sentinel-2** | **COMPLETED** | `HttpCopernicusClient` with OAuth2 token cache, retries, Catalog/Stats/Process APIs (requires live CDSE creds at runtime) |
| **Monitoring & Change Detection** | **COMPLETED** | Configurable `-0.15` NDVI loss threshold, `ChangeEvent` persistence, review -> `MitigationAction` |
| **Field Operations & Tree Registry** | **COMPLETED** | Transactional DB persistence, real `MitigationAction` FK, verification history |
| **Evidence Vault & MinIO S3** | **COMPLETED** | MinIO upload/download, SHA-256 hashing, `UPLOADED -> VERIFIED/REJECTED` workflow |
| **Compliance Engine & KPI** | **COMPLETED** | Real DB aggregation, MoEFCC thresholds, `Verified-Obligation Coverage (%)` KPI |
| **Mitigation Actions** | **COMPLETED** | Full CRUD + automatic creation on confirmed change events |
| **Reports & PDF Export** | **COMPLETED** | Summary/compliance/evidence JSON + Apache PDFBox PDF export |
| **Audit Logging** | **COMPLETED** | SHA-256 hash-chained `audit_logs` across all core mutations |
| **Frontend Integration** | **COMPLETED** | `frontend/src/api/client.js` updated to attach JWT `authHeaders()` across all protected routes |
| **SkySplat 3D Reconstruction** | **BLOCKED** | Unrelated Python/CUDA 3DGS research workspace (`nvcc`/MSVC missing on Windows host) |

# RITAM — Spring Boot Testing Report

**Execution Command:** `cd backend-java && mvn -B test`  
**Host Environment:** Eclipse Adoptium OpenJDK `17.0.20.1`, Apache Maven `3.9.16`, Spring Boot `3.3.5` (Docker not installed locally; H2 PostgreSQL-mode + Hibernate Spatial used for local test profile, with `CopernicusClient` and `ObjectStorageService` mocked via `@MockBean`).

## Observed Results
- `GeoJsonAndHashUtilTest`: **3 passed, 0 failed** (Polygon->MultiPolygon parsing, WGS84 geodesic area, out-of-bounds rejection, deterministic SHA-256).
- `ComplianceCalculationsTest`: **2 passed, 0 failed** (MoEFCC survival & verification rates and threshold classification).
- `JwtTokenProviderTest`: **3 passed, 0 failed** (HS256 token generation/validation, tampered token rejection, fail-fast on missing production secret).
- `EndToEndWorkflowIntegrationTest`: **1 passed, 0 failed** (Full Spring Boot + Security + JPA + MockMvc end-to-end flow: register, form-login, `/me`, Project creation + geodetic area, OrgB `403` tenant isolation, Baseline, Obligation, Satellite scene search & NDVI compare -> `ChangeEvent`, RBAC `403` vs `200` monitoring review -> `MitigationAction`, Field tree record & verify, Evidence upload/verify/download, Compliance KPI, and real PDFBox `%PDF-` export).
- **Total:** **9 tests run, 0 failures, 0 errors, 0 skipped (`BUILD SUCCESS` in 32.62s).**

## Known Limitations
- Live PostgreSQL/PostGIS, MinIO, and Copernicus CDSE network calls were not executed locally because Docker is unavailable on this host and live CDSE credentials are not injected in the test profile.

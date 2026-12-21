# RITAM — Spring Boot Architecture

## Overview
`backend-java/` is a modular Spring Boot 3.3.5 REST API targeting PostgreSQL + PostGIS (via Hibernate Spatial 6.5 & JTS), Flyway migrations, MinIO S3 object storage, and Copernicus Data Space Ecosystem (CDSE) Sentinel-2 L2A APIs.

## Package Structure (`com.ritam`)
- `config/`: `SecurityConfig`, `CorsConfig`, `StorageConfig` (MinIO), `OpenApiConfig` (Swagger/OpenAPI), `HttpClientConfig` (`RestClient`), `RitamProperties`.
- `security/`: `JwtTokenProvider` (HS256, fail-fast on missing prod secret), `JwtAuthenticationFilter`, `CustomUserDetailsService`, `RitamUserDetails`, `TenantContext` (organization multi-tenancy).
- `auth/`, `user/`, `organization/`: Registration, OAuth2 form & JSON login, refresh token rotation, logout, `/me`.
- `project/`: PostGIS `MultiPolygon` (`SRID=4326`), native `ST_Area(boundary::geography) / 10000.0` geodetic area.
- `baseline/`: Historical spatial & NDVI baselines (append-only history).
- `obligation/`: 8 environmental obligation categories with configurable JSON compliance criteria.
- `integration.copernicus/` & `satellite/`: `CopernicusClient` adapter (`HttpCopernicusClient` with OAuth2 token cache, retries, Catalog search, Statistical NDVI, Process PNG overlays).
- `monitoring/`: `ChangeEvent` persistence, configurable vegetation-loss threshold (`-0.15`), review workflow creating `MitigationAction`.
- `tree/` & `field/`: `TreeIdentity`, `TreeVerificationHistory`, transactional tree recording & verification.
- `evidence/` & `storage/`: `MinioObjectStorageService`, SHA-256 hashing, `UPLOADED -> PENDING_REVIEW -> VERIFIED | REJECTED` lifecycle.
- `compliance/`: `ComplianceService` computing MoEFCC survival/verification rates and `Verified-Obligation Coverage (%)` KPI from real DB records.
- `mitigation/`: `MitigationAction` lifecycle and progress tracking.
- `reports/`: JSON summary/compliance/evidence reports and real Apache PDFBox PDF export.
- `audit/`: `AuditService` with SHA-256 hash-chained `audit_logs`.
- `common/`: `GlobalExceptionHandler`, `GeoJsonUtil`, `Sha256Util`.

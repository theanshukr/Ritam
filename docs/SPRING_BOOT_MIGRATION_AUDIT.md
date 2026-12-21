# RITAM — Spring Boot Migration Audit & Strategy

**Audit Date:** 2026-12-21  
**Source Backend:** `backend/` (Python FastAPI + Async SQLAlchemy + GeoAlchemy2 + Alembic)  
**Target Backend:** `backend-java/` (Spring Boot 3.x + Spring Security + Hibernate Spatial + Flyway)  
**Host Toolchain Observed:** Eclipse Adoptium OpenJDK `17.0.20.1`, Apache Maven `3.9.16`, Docker unavailable locally (`pom.xml` configured for Java 17 compatibility, source-compatible with Java 21).

---

## 1. Existing Backend Architecture

- **Framework:** FastAPI (`backend/app/main.py`) mounted under `/api/v1` (`backend/app/api/v1/api.py`).
- **Persistence:** Async SQLAlchemy (`asyncpg`) with `GeoAlchemy2` (`SRID=4326`) targeting PostgreSQL + PostGIS, managed by Alembic (`backend/alembic/versions/`).
- **Security:** `OAuth2PasswordBearer` (`/api/v1/auth/login`), `HS256` JWT (`python-jose`), `bcrypt` password hashing, and role dependencies (`AUTHORITY`, `DEVELOPER`, `FIELD_OFFICER`, `ADMIN`) in `backend/app/api/deps.py`.
- **Satellite Integration:** `sentinelhub==3.11.5` in `backend/app/services/satellite/sentinel.py` authenticating via Copernicus Data Space Ecosystem (CDSE) OAuth2 and running server-side Evalscripts for NDVI, True Color, and SCL.
- **Object Storage:** MinIO container defined in `docker-compose.yml` (`9000`/`9001`), but no S3 SDK client is implemented in Python.

---

## 2. All Existing API Endpoints

| Module | Method & Path | Auth | Current Behavior |
|---|---|---|---|
| **Auth** | `POST /api/v1/auth/login` | Public | OAuth2 form (`username`, `password`) -> `{access_token, token_type}` |
| **Auth** | `POST /api/v1/auth/register` | Public | JSON `{email, password, full_name, role}` -> `{access_token, token_type}` |
| **Projects** | `GET /api/v1/projects/` | JWT | Tenant-filtered (`organization_id`) projects with `ST_AsGeoJSON(boundary)` |
| **Projects** | `POST /api/v1/projects/` | JWT | Accepts `{name, description, geojson_boundary}`, normalizes to `MultiPolygon` `SRID=4326`, computes `ST_Area(...geography)/10000.0` |
| **Baselines** | `GET /api/v1/baselines/` | Public | Stub returning `{"message": "List of baselines"}` |
| **Baselines** | `POST /api/v1/baselines/` | Public | Stub returning `{"message": "Baseline created"}` |
| **Field** | `POST /api/v1/field/trees/record` | JWT | Multipart form; computes SHA-256, but `# await db.commit()` is commented out |
| **Field** | `POST /api/v1/field/trees/{tag}/verify` | `FIELD_OFFICER`/`ADMIN` | Stub returning verification string without DB write |
| **Compliance** | `GET /api/v1/compliance/{project_id}` | Public | **Broken:** passes 2 args `(survival, verification)` to 3-arg `assess_compliance_status(...)` -> `TypeError`; hardcoded `800, 1000` |
| **Monitoring** | `GET /api/v1/monitoring/` | JWT | Lists `ChangeEvent` rows filtered by `project_id` and `Project.organization_id` |
| **Monitoring** | `POST /api/v1/monitoring/{change_id}/review` | JWT | Sets `CONFIRMED`/`REJECTED`; creates `MitigationAction` (`PLANNED`, +90d) on `CONFIRMED` |
| **Actions** | `GET /api/v1/actions/` | JWT | Lists `MitigationAction` rows filtered by `project_id` and org |
| **Actions** | `PATCH /api/v1/actions/{action_id}` | JWT | Updates `completed_quantity`, `verified_quantity`, `surviving_quantity`, `deadline` |
| **Reports** | `GET /api/v1/reports/{project_id}/summary` | JWT | Aggregates `MitigationAction` + `ComplianceEngine` + latest `EvidenceRecord` |
| **Satellite** | `GET/POST /api/v1/satellite/{project_id}/scenes` | JWT | Copernicus CDSE catalog search |
| **Satellite** | `GET/POST /api/v1/satellite/{project_id}/ndvi` | JWT | Computes NDVI stats and persists `SatelliteScene` |
| **Satellite** | `GET/POST /api/v1/satellite/{project_id}/compare` | JWT | Compares baseline vs current NDVI; creates `ChangeEvent` + `EvidenceRecord` if `delta < -0.15` |
| **Satellite** | `GET /api/v1/satellite/{project_id}/history` | JWT | Queries persisted `SatelliteScene` rows |
| **Satellite** | `GET /api/v1/satellite/{project_id}/ndvi-overlay` | JWT | Returns color-mapped RGBA PNG (`image/png`) |
| **Satellite** | `GET /api/v1/satellite/{project_id}/true-color` | Public | Returns true-color RGB PNG (`image/png`) |

---

## 3. Existing Database Models & Relationships

Defined in `backend/alembic/versions/7e114bad7185_initial_schema.py` and `8f3a2b1c4d5e_add_satellite_scenes.py`:
- `organizations` (`id` UUID PK, `name`, `org_type`, `contact_email`, `created_at`, `updated_at`)
- `users` (`id` UUID PK, `email` unique, `hashed_password`, `full_name`, `role` enum, `is_active`, `organization_id` FK -> `organizations.id`)
- `projects` (`id` UUID PK, `name`, `description`, `status` enum, `organization_id` FK, `boundary` `Geometry(MultiPolygon, 4326)`, `area_hectares`)
- `baselines` (`id` UUID PK, `project_id` FK, `estimated_trees`, `green_cover_percentage`, `vegetation_condition`, `sensitive_zones_count`, `spatial_data` `Geometry(MultiPolygon, 4326)`)
- `satellite_scenes` (`id` UUID PK, `project_id` FK, `scene_id`, `acquisition_date`, `cloud_cover_pct`, `source`, `provider`, `ndvi_mean/min/max`, `image_url`, `metadata_json`)
- `change_events` (`id` UUID PK, `project_id` FK, `indicator`, `change_type`, `severity`, `confidence`, `status`, `location` `Geometry(Polygon, 4326)`, `evidence_data` JSON)
- `mitigation_actions` (`id` UUID PK, `project_id` FK, `action_type`, `target_quantity`, `completed_quantity`, `verified_quantity`, `surviving_quantity`, `location` `Geometry(Polygon, 4326)`, `status` enum, `deadline`)
- `tree_identities` (`id` UUID PK, `mitigation_action_id` FK, `species`, `status` enum, `location` `Geometry(Point, 4326)`, `last_verified`)
- `evidence_records` (`id` UUID PK, `entity_id`, `entity_type`, `evidence_type`, `url`, `file_hash_sha256`, `metadata_json`, `location` `Geometry(Point, 4326)`, `uploaded_by` FK -> `users.id`)
- `audit_logs` (`id` UUID PK, `user_id` FK, `action`, `entity_type`, `entity_id`, `changes` JSON)

---

## 4. Existing Business Logic

- **Geodetic Area:** `ST_Area(boundary::geography) / 10000.0` (never planar).
- **NDVI Change Classification:** `delta < -0.15` -> `VEGETATION_LOSS`, `delta > +0.15` -> `VEGETATION_GAIN`, else `STABLE`.
- **Statutory Compliance (`ComplianceEngine`):**
  - `survival_rate = (surviving / verified) * 100`
  - `verification_rate = (verified / target) * 100`
  - `target == 0` -> `BASELINE_ONLY`; `verified < target * 0.8` -> `NEEDS_ATTENTION`; `survival_rate < 70.0` -> `AT_RISK`; else `COMPLIANT`.

---

## 5. Working Features
- JWT login/register, PostGIS project creation & listing, MapTiler 2D/3D frontend consumption, Copernicus Sentinel-2 CDSE scene discovery, NDVI statistics, NDVI/True-Color PNG overlays, and `ChangeEvent` review -> `MitigationAction` creation.

## 6. Incomplete Features
- `baselines` endpoints (stubs only), MinIO S3 upload/download (URI string only), `EvidenceComplianceView` (hardcoded arrays), `AskRitamView` (static mock), and `environmental_obligations` (not yet modeled in Python).

## 7. Broken Features
- `GET /api/v1/compliance/{project_id}` throws `TypeError` (2 args vs 3 args).
- `POST /api/v1/field/trees/record` has `# await db.commit()` commented out and uses random `uuid.uuid4()` for `mitigation_action_id` FK.
- `backend/test_sentinel.py` fails pytest collection; `test_monitoring.py` fails without `pytest-asyncio`.

---

## 8. Required Spring Boot Modules

`backend-java/` modular package layout under `com.ritam`:
`config`, `security`, `auth`, `organization`, `user`, `project`, `baseline`, `obligation`, `satellite`, `integration.copernicus`, `monitoring`, `field`, `tree`, `evidence`, `storage`, `mitigation`, `compliance`, `reports`, `audit`, `common`.

---

## 9. Migration Strategy

1. **Preserve Schema Compatibility:** Flyway `V1__baseline_schema.sql` mirrors existing Alembic tables/enums/PostGIS columns; `V2__obligations_evidence_audit_enhancements.sql` adds `environmental_obligations`, refresh tokens, evidence verification statuses (`UPLOADED`, `PENDING_REVIEW`, `VERIFIED`, `REJECTED`), tree/field enhancements, and tamper-evident `audit_logs` hash chaining without breaking existing tables.
2. **Additive API Parity:** All existing frontend endpoints in `frontend/src/api/client.js` are preserved at `/api/v1/...` with compatible JSON/binary payloads, while new endpoints (`/obligations`, `/trees`, `/evidence`, `/auth/refresh`, `/auth/logout`, `/auth/me`, `/reports/*/export`) expand the platform.
3. **Copernicus Adapter:** `CopernicusClient` implements OAuth2 token caching, retries/backoff, timeouts, Catalog search, Statistical/Process API NDVI, and PNG overlay retrieval, with clean interface boundaries.

---

## 10. Frontend Compatibility Requirements

From `frontend/src/api/client.js`:
- `POST /api/v1/auth/login` must accept `application/x-www-form-urlencoded` (`username`, `password`) **and** optionally JSON, returning `{access_token, token_type, refresh_token?}`.
- `GET /api/v1/projects/` returns an array of `{id, name, description, status, organization_id, area_hectares, boundary}` where `boundary` is a GeoJSON object.
- `GET /api/v1/satellite/{id}/ndvi-overlay` and `/true-color` return `image/png` bytes.
- CORS must allow `http://localhost:5173` and `http://127.0.0.1:5173` (configurable via env).

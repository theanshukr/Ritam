# RITAM — PostgreSQL 18 + PostGIS Configuration Report (Stages 2–4)

**Date:** 2026-12-21  
**PostgreSQL Server:** `PostgreSQL 18.6 on x86_64-windows` (`localhost:5432`)  
**Scope:** Stages 2–4 completed; **stopped prior to Flyway migrations `V1`–`V11`** per authorization.

---

## 1. Database Creation Status
- **Database:** `ritam_db`
- **Status:** **CREATED** (did not previously exist; no existing databases were modified or dropped).
- **Encoding / Connectivity:** Verified via both `postgres` and `ritam_user`.

## 2. Application User Status
- **Role:** `ritam_user`
- **Status:** **CREATED** with a locally generated 24-byte cryptographic random password (never logged or printed).
- **Separation of Privileges:** `ritam_user` is a dedicated non-superuser application role; `postgres` superuser is **not** used in Spring Boot or stored in `.env`.

## 3. Enabled Extensions and Versions
Executed inside `ritam_db` as `postgres`:
- **`postgis`:** `3.7.0`
  - `PostGIS_Full_Version()`: `POSTGIS="3.7.0 3.7.0" [EXTENSION] PGSQL="180" GEOS="3.15.1-CAPI-1.21.2" PROJ="9.8.1 NETWORK_ENABLED=OFF ..."`
  - `PostGIS_Version()`: `3.7 USE_GEOS=1 USE_PROJ=1 USE_STATS=1`
- **`uuid-ossp`:** `1.1`
  - `uuid_generate_v4()`: Verified returning valid UUID v4 (`0448b6b6-ee21-411a-9217-bda550c38bf7` via `ritam_user`).

## 4. Permissions and Ownership
- **`ritam_db` Owner:** `ritam_user` (`SELECT d.datname, pg_get_userbyid(d.datdba) AS owner FROM pg_database d WHERE d.datname='ritam_db';` -> `ritam_user`).
- **Schema `public` Privilege:** `GRANT ALL ON SCHEMA public TO ritam_user;` applied; verified `has_schema_privilege('ritam_user', 'public', 'CREATE') = t`.

## 5. Environment Configuration Status
Created gitignored `backend-java/.env` matching `backend-java/src/main/resources/application.yml` and `backend-java/.env.example`:
- `DATABASE_URL=jdbc:postgresql://localhost:5432/ritam_db`
- `DATABASE_USER=ritam_user`
- `DATABASE_PASSWORD` *(set locally; redacted)*
- `SECRET_KEY` *(locally generated 32-byte hex secret; redacted)*
- `ALLOW_INSECURE_DEV_SECRET=false`
- `ACCESS_TOKEN_EXPIRE_MINUTES=30`
- `REFRESH_TOKEN_EXPIRE_DAYS=7`
- `CORS_ALLOWED_ORIGINS=http://localhost:5173,http://127.0.0.1:5173`
- `STORAGE_PROVIDER=local`
- `LOCAL_STORAGE_PATH=./storage/ritam`
- `PADDLE_OCR_URL=http://127.0.0.1:8091`
- `QWEN_DOC_AI_URL=http://127.0.0.1:8093`
- `RASTER_SERVICE_URL=http://127.0.0.1:8094`
- `VISION_SERVICE_URL=http://127.0.0.1:8095`

Preserved `backend-java/src/main/resources/application-test.yml` (H2GIS test profile) and `application.yml` untouched.

## 6. Security Verification
- **Administrator Authentication:** Verified via Windows `Get-Credential` (`SecureString` in memory only; cleared via `$env:PGPASSWORD = $null` immediately after use).
- **Authentication Method:** `pg_hba.conf` enforces `scram-sha-256` on all rules (no `trust` rules active).
- **Application User Connectivity:** Verified `ritam_user` authenticates to `ritam_db` over `localhost:5432` and executes `PostGIS_Version()` and `uuid_generate_v4()`.
- **Git Ignore Status:** `git check-ignore -v backend-java/.env` -> `.gitignore:41:.env	backend-java/.env` (`git status --short` shows clean/untracked-ignored).
- **Unmodified Protected Scopes:** Flyway `V1`–`V11`, teammate map files, and Copernicus/CDSE configuration were not modified.

## 7. Remaining Blockers
- **Flyway Migrations `V1`–`V11` & Live Spatial / Spring Boot Verification:** Not yet executed (stopped intentionally prior to Stage 5 per instruction). Note: When launching Spring Boot locally on Windows, ensure `backend-java/.env` variables are loaded into the process environment (Spring Boot does not auto-parse `.env` without an env-loader).
- **Copernicus CDSE (`INFRA-02`):** Unchanged (`401 invalid_client`), outside the scope of this task.

# RITAM — PostgreSQL 18 & PostGIS Infrastructure Audit

**Audit Date:** 2026-12-21  
**Mode:** Read-Only Infrastructure & Repository Audit (no system, database, or configuration changes performed)

---

## 1. Current Installation Status

- **PostgreSQL Installation:** Only **one** PostgreSQL version (`18.6`) is installed under `C:\Program Files\PostgreSQL\18`.
- **Windows Service:** `postgresql-x64-18` is **Running** with `StartMode = Auto`.
- **Service Command:** `"C:\Program Files\PostgreSQL\18\bin\pg_ctl.exe" runservice -N "postgresql-x64-18" -D "C:\Program Files\PostgreSQL\18\data" -w`
- **Cluster Version (`PG_VERSION`):** `18`

---

## 2. PostgreSQL Version and Paths

| Component | Verified Status / Path |
|---|---|
| **Server / Client Version** | `PostgreSQL 18.6` (`psql (PostgreSQL) 18.6`) |
| **Installation Root** | `C:\Program Files\PostgreSQL\18` |
| **Data Directory (Cluster)** | `C:\Program Files\PostgreSQL\18\data` (exists) |
| **`psql.exe`** | Present (`C:\Program Files\PostgreSQL\18\bin\psql.exe`) |
| **`pg_ctl.exe`** | Present (`C:\Program Files\PostgreSQL\18\bin\pg_ctl.exe`) |
| **`pg_config.exe`** | Present (`C:\Program Files\PostgreSQL\18\bin\pg_config.exe`; `BINDIR=C:/PROGRA~1/POSTGR~1/18/bin`, `LIBDIR=C:/PROGRA~1/POSTGR~1/18/lib`, `SHAREDIR=C:/PROGRA~1/POSTGR~1/18/share`) |
| **`stackbuilder.exe`** | Present (`C:\Program Files\PostgreSQL\18\bin\stackbuilder.exe`) |
| **Port & Listen Addresses** | `port = 5432`, `listen_addresses = '*'` (`postgresql.conf`) |
| **Configuration Files** | `C:\Program Files\PostgreSQL\18\data\postgresql.conf` and `C:\Program Files\PostgreSQL\18\data\pg_hba.conf` |
| **Log Files** | `logging_collector = on`; logs under `C:\Program Files\PostgreSQL\18\data\log\` (latest observed: `postgresql-2026-12-20_122240.log`) |

---

## 3. PostGIS Installation Status

**Classification:** **`COMPLETELY MISSING`**

Inspection of `C:\Program Files\PostgreSQL\18\share\extension`, `bin`, and `lib` confirmed:
- `postgis.control`: **Missing** (`0` `*postgis*` files in `share\extension`)
- `postgis--*.sql`: **Missing**
- `postgis_raster.control`: **Missing**
- `postgis_topology.control`: **Missing**
- PostGIS / GEOS / GDAL DLLs (`*postgis*`, `*gdal*`, `*geos*` in `bin\` and `lib\`): **`0` files found**

> Because PostGIS binaries and extension SQL scripts are absent from PostgreSQL 18, `CREATE EXTENSION IF NOT EXISTS postgis;` in `V1__baseline_schema.sql` cannot succeed until PostGIS for PostgreSQL 18 is installed.

---

## 4. Authentication Status

- **`pg_hba.conf` Active Rules:** All local and TCP (`127.0.0.1/32`, `::1/128`) connections use `scram-sha-256`.
- **Non-Interactive Superuser Test (`psql -w -h localhost -p 5432 -U postgres -d postgres -c "SELECT version();"`):**
  - Failed with exit code `2`: `fe_sendauth: no password supplied`.
- **Existing `postgres` Password:** Unknown / not stored in workspace environment files.
- **Safest Recovery Procedure (Non-Destructive):**
  1. Back up `C:\Program Files\PostgreSQL\18\data\pg_hba.conf`.
  2. Temporarily change `127.0.0.1/32` and `::1/128` auth methods from `scram-sha-256` to `trust` (requires Administrator privileges on Windows).
  3. Reload/restart `postgresql-x64-18` (`pg_ctl reload` or `Restart-Service postgresql-x64-18`).
  4. Connect as `postgres` without a password and set a known strong password via `ALTER USER postgres WITH PASSWORD '...';`.
  5. Immediately restore `pg_hba.conf` back to `scram-sha-256` and reload the service.

---

## 5. Database and User Status

- **Live Enumeration:** Blocked until `postgres` superuser access is restored.
- **Required Application Database & Role (from `application.yml` & `.env.example`):**
  - **Database:** `ritam_db`
  - **Application User:** `ritam_user`
  - **JDBC URL:** `jdbc:postgresql://localhost:5432/ritam_db`
  - **Permissions Required:**
    - `ritam_user` must own `ritam_db` (or have `CREATE`, `USAGE` on schema `public` and privileges on all tables/sequences) so Flyway can create `flyway_schema_history` and execute `V1`–`V11`.
    - Superuser (`postgres`) should pre-create `CREATE EXTENSION IF NOT EXISTS postgis;` and `CREATE EXTENSION IF NOT EXISTS "uuid-ossp";` in `ritam_db` (or grant superuser temporarily during initial `V1` migration if needed — pre-creating as `postgres` is safer because `ritam_user` does not need permanent superuser privileges).
- **`backend-java/.env` Status:** Does **not** exist yet (`backend-java/.env exists: False`).

---

## 6. Backend Compatibility Assessment

Inspection of `backend-java/pom.xml`, `application.yml`, `application-test.yml`, `V1`–`V11`, and Java repositories confirms the backend is **already designed for PostgreSQL + PostGIS**:

- **Java / Spring Boot:** Java 17 target in `pom.xml` (running on JDK 17 / compatible with Java 21), Spring Boot `3.3.5`.
- **Dependencies (`pom.xml`):**
  - `org.postgresql:postgresql` (runtime)
  - `org.hibernate.orm:hibernate-spatial`
  - `org.locationtech.jts:jts-core` (`1.19.0`)
  - `org.flywaydb:flyway-core` + `org.flywaydb:flyway-database-postgresql`
  - `com.h2database:h2` (`test` scope)
- **Datasource & Flyway Config (`application.yml`):**
  - `spring.datasource.url: ${DATABASE_URL:jdbc:postgresql://localhost:5432/ritam_db}`
  - `spring.datasource.username: ${DATABASE_USER:ritam_user}`
  - `spring.datasource.password: ${DATABASE_PASSWORD:ritam_password}`
  - `spring.jpa.hibernate.ddl-auto: validate`
  - `spring.flyway.enabled: true`, `locations: classpath:db/migration`, `baseline-on-migrate: true`
- **H2/H2GIS Test Separation (`application-test.yml`):**
  - Uses `jdbc:h2:mem:ritam_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1`, `ddl-auto: create-drop`, `flyway.enabled: false`. Remains completely isolated from the PostgreSQL development profile.
- **PostGIS Usage in `V1`–`V11` & Java Native Queries:**
  - **Extensions (`V1`):** `postgis`, `"uuid-ossp"`
  - **Spatial Columns (SRID `4326`):** `geometry(MultiPolygon, 4326)` (`V1`, `V2`, `V3`), `geometry(Polygon, 4326)` (`V1`), `geometry(Point, 4326)` (`V1`, `V3`, `V8`), `geometry(Geometry, 4326)` (`V4`, `V5`, `V6`)
  - **GIST Spatial Indexes (`V1`–`V8`):** `idx_projects_boundary`, `idx_baselines_spatial_data`, `idx_change_events_location`, `idx_mitigation_actions_location`, `idx_tree_identities_location`, `idx_evidence_records_location`, `idx_obligations_area`, `idx_extracted_coords_point`, `idx_geom_reviews_geom`, `idx_project_geometries_geom`, `idx_sat_obs_footprint`, `idx_ecz_geometry`, `idx_fi_target_location`
  - **Native PostGIS Queries in Java:**
    - `ProjectRepository.java`: `SELECT ST_Area(boundary::geography) / 10000.0 FROM projects WHERE id = :projectId`
    - `ProjectGeometryRepository.java`: `SELECT ST_Area(geometry_data::geography) / 10000.0 FROM project_geometry_versions WHERE id = :versionId`
- **Environment Variable Names (`application.yml` & `.env.example`):**
  - `DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD`, `SECRET_KEY`, `ALLOW_INSECURE_DEV_SECRET`, `ACCESS_TOKEN_EXPIRE_MINUTES`, `REFRESH_TOKEN_EXPIRE_DAYS`, `CORS_ALLOWED_ORIGINS`, `STORAGE_PROVIDER`, `LOCAL_STORAGE_PATH` (plus optional `MINIO_*`, `SENTINEL_*`, `*_URL`).

---

## 7. Exact Identified Blockers

1. **Missing PostGIS Extension for PostgreSQL 18 (`INFRA-01a`):** Zero PostGIS control/SQL/DLL files exist under `C:\Program Files\PostgreSQL\18`.
2. **Unknown `postgres` Superuser Password (`INFRA-01b`):** `scram-sha-256` authentication is active and non-interactive superuser login fails without a password.
3. **Missing `backend-java/.env` (`INFRA-01c`):** No local ignored `.env` file exists for `DATABASE_URL` / `DATABASE_USER` / `DATABASE_PASSWORD` / `SECRET_KEY`.

---

## 8. Recommended Installation and Recovery Commands (For Execution After Approval)

> **Note:** None of the commands below have been run. They are provided for review prior to execution.

### A. Install PostGIS for PostgreSQL 18
- Launch EDB Application Stack Builder (present at `C:\Program Files\PostgreSQL\18\bin\stackbuilder.exe`), select `PostgreSQL 18 (x64) on port 5432` → `Spatial Extensions` → `PostGIS` bundle for PG 18.
- *Alternative (if Stack Builder repository lacks PG 18 PostGIS):* Download the official Windows PostGIS ZIP/installer matching PostgreSQL 18 (`x64`) from OSGeo/PostGIS and extract into `C:\Program Files\PostgreSQL\18\`.

### B. Recover `postgres` Superuser Password Safely (Elevated PowerShell)
```powershell
Copy-Item "C:\Program Files\PostgreSQL\18\data\pg_hba.conf" "C:\Program Files\PostgreSQL\18\data\pg_hba.conf.bak"
# Temporarily switch 127.0.0.1/32 and ::1/128 from scram-sha-256 to trust, then:
Restart-Service postgresql-x64-18
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" -h localhost -p 5432 -U postgres -d postgres -c "ALTER USER postgres WITH PASSWORD '<NEW_STRONG_PASSWORD>';"
# Immediately restore pg_hba.conf.bak -> pg_hba.conf, then:
Restart-Service postgresql-x64-18
```

### C. Provision `ritam_user`, `ritam_db`, and PostGIS
```sql
CREATE USER ritam_user WITH PASSWORD '<APP_DB_PASSWORD>';
CREATE DATABASE ritam_db OWNER ritam_user;
\c ritam_db
CREATE EXTENSION IF NOT EXISTS postgis;
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
GRANT ALL ON SCHEMA public TO ritam_user;
```

---

## 9. Step-by-Step Execution Plan (Awaiting User Approval)

1. **Install PostGIS for PostgreSQL 18** via Stack Builder (or verified Windows binary matching PG 18) and confirm `postgis.control` + DLLs exist.
2. **Recover `postgres` superuser access** using temporary `pg_hba.conf` `trust` backup/restore procedure, immediately restoring `scram-sha-256`.
3. **Create `ritam_user` and `ritam_db`** owned by `ritam_user`, leaving all existing clusters/databases untouched.
4. **Enable `postgis` and `uuid-ossp`** inside `ritam_db` as `postgres`.
5. **Verify PostGIS functions** (`SELECT PostGIS_Full_Version();`, `ST_Area(ST_GeomFromText('POLYGON((77.5 28.7, 77.54 28.7, 77.54 28.74, 77.5 28.74, 77.5 28.7))', 4326)::geography) / 10000.0;`).
6. **Create `backend-java/.env`** (from `.env.example`, ignored by Git) with `ritam_db`, `ritam_user`, strong `DATABASE_PASSWORD`, strong `SECRET_KEY`, and `STORAGE_PROVIDER=local`.
7. **Run Spring Boot against live `ritam_db`** to execute Flyway migrations `V1`–`V11` and verify `flyway_schema_history` (`11` migrations succeeded) and Hibernate `ddl-auto: validate`.
8. **Verify live spatial queries & backend health** (`GET /actuator/health`, `ST_Area` native queries on `projects` and `project_geometry_versions`, and confirm `mvn -B test` H2GIS profile remains green).

---

## 10. Verification Checklist

- [ ] `postgis.control` and PostGIS DLLs present under `C:\Program Files\PostgreSQL\18\`
- [ ] `pg_hba.conf` restored to `scram-sha-256` after `postgres` password reset
- [ ] `ritam_db` and `ritam_user` created without modifying existing databases
- [ ] `SELECT PostGIS_Full_Version();` succeeds in `ritam_db`
- [ ] `backend-java/.env` created (gitignored, no secrets printed/committed)
- [ ] Flyway `V1`–`V11` applied cleanly in `flyway_schema_history`
- [ ] Hibernate `ddl-auto: validate` passes against `ritam_db`
- [ ] Native PostGIS `ST_Area(...::geography)` queries verified
- [ ] `mvn -B test` (`test` H2GIS profile) still passes `26/26`

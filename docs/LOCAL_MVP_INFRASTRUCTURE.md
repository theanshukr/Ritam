# RITAM — Local MVP Infrastructure Guide

## 1. Local PostgreSQL 18 + PostGIS Setup
On this host, `postgresql-x64-18` is installed at `C:\Program Files\PostgreSQL\18`, but the **PostGIS extension** (`postgis*` in `share/extension/`) is not yet installed.
1. Install **PostGIS Bundle for PostgreSQL 18** via PostgreSQL **Application Stack Builder** (Spatial Extensions -> PostGIS).
2. Connect as `postgres` superuser (`psql -h localhost -p 5432 -U postgres`) and run:
```sql
CREATE USER ritam_user WITH PASSWORD 'your_strong_password';
CREATE DATABASE ritam_db OWNER ritam_user;
\c ritam_db
CREATE EXTENSION IF NOT EXISTS postgis;
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
GRANT ALL PRIVILEGES ON DATABASE ritam_db TO ritam_user;
```
3. Configure `backend-java/.env` from `backend-java/.env.example` (`DATABASE_URL=jdbc:postgresql://localhost:5432/ritam_db`). Flyway (`V1`–`V5`) runs automatically on startup.

## 2. Local Filesystem Storage (`STORAGE_PROVIDER=local`)
- Default MVP mode: `STORAGE_PROVIDER=local`, `LOCAL_STORAGE_PATH=./storage/ritam`.
- Managed by `LocalFileStorageService` behind `ObjectStorageService` (switchable to `STORAGE_PROVIDER=minio` with zero business-logic changes).
- Organizes files by tenant/project/category/UUID, enforces path traversal protection, and stores only relative `local://ritam/...` keys in PostgreSQL.

## 3. Startup Commands (4 Local Services)
- **PaddleOCR (`:8091`):** `cd C:\Users\MANIK MEHRA\ordexa\ocr-service && .\.venv\Scripts\python.exe -m uvicorn app.main:app --host 127.0.0.1 --port 8091`
- **Qwen Document AI (`:8093`):** `cd C:\Users\MANIK MEHRA\RITAM\ai\ritam-doc-ai && & "C:\Users\MANIK MEHRA\ordexa\ai-service\.venv\Scripts\python.exe" -m uvicorn app.main:app --host 127.0.0.1 --port 8093`
- **Raster Service (`:8094`):** `cd C:\Users\MANIK MEHRA\RITAM\ai\ritam-raster-service && .\.venv\Scripts\python.exe -m uvicorn app.main:app --host 127.0.0.1 --port 8094`
- **Spring Boot (`:8000`):** `cd C:\Users\MANIK MEHRA\RITAM\backend-java && mvn spring-boot:run`
- **Frontend (`:5173`):** `cd C:\Users\MANIK MEHRA\RITAM\frontend && npm run dev`

# RITAM — FastAPI to Spring Boot Migration Guide

1. **Database:** Point `DATABASE_URL` (`jdbc:postgresql://...`) to the existing PostgreSQL + PostGIS database. Flyway (`V1` + `V2`) uses `IF NOT EXISTS` and `baseline-on-migrate: true` to preserve existing data while adding `environmental_obligations`, `refresh_tokens`, `tree_verification_history`, and audit/evidence columns.
2. **Backend Startup:** Run `cd backend-java && mvn spring-boot:run` on port `8000` (with `SECRET_KEY` configured).
3. **Frontend Compatibility:** `frontend/src/api/client.js` remains compatible with `/api/v1/...` and has been updated to send `Authorization: Bearer <token>` headers on monitoring, field, compliance, and satellite endpoints.
4. **Legacy Python Backend:** `backend/` remains untouched in the repository for reference until cutover is complete.

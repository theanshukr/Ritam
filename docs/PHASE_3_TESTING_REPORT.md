# RITAM — Phase 3 Testing Report

- Verified in `Phases1To4EndToEndScenariosTest` (`mvn -B test`, **16/16 passed**):
  - Unapproved boundary blocks baseline creation (`400 Bad Request`).
  - Empty observation window produces `status=INCOMPLETE`, `qualityFlag=INSUFFICIENT_IMAGERY`, and blocks approval (`400 Bad Request`).
  - Valid observation window computes NDVI & vegetation density (`REVIEW_PENDING`), enforces `403` for `DEVELOPER`, and allows `AUTHORITY` approval (`APPROVED`).
- Live PostgreSQL/PostGIS & live Copernicus CDSE execution remain pending live DB/network credentials.

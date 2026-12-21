# RITAM — Spring Boot API Documentation

Base URL: `http://localhost:8000/api/v1`  
Interactive Swagger UI: `http://localhost:8000/swagger-ui.html`  
OpenAPI JSON: `http://localhost:8000/v3/api-docs`

## Endpoints by Module

- **Auth (`/auth`)**
  - `POST /auth/register` — Register user & organization -> `{access_token, refresh_token, token_type}`
  - `POST /auth/login` — Supports `application/x-www-form-urlencoded` (`username`, `password`) and `application/json` (`email`, `password`)
  - `POST /auth/refresh` — Rotate refresh token
  - `POST /auth/logout` — Revoke active refresh tokens
  - `GET /auth/me` — Current authenticated user profile
- **Projects (`/projects`)**
  - `GET /projects`, `POST /projects`, `GET /projects/{id}`, `PUT /projects/{id}`, `DELETE /projects/{id}`
- **Baselines (`/baselines`)**
  - `POST /baselines`, `GET /baselines`, `GET /baselines/{id}`, `GET /projects/{projectId}/baselines`, `PUT /baselines/{id}`
- **Obligations (`/obligations`)**
  - `POST /obligations`, `GET /obligations`, `GET /obligations/{id}`, `GET /projects/{projectId}/obligations`, `PUT /obligations/{id}`, `PATCH /obligations/{id}/status`
- **Satellite (`/satellite/{projectId}`)**
  - `GET|POST /scenes`, `GET|POST /ndvi`, `GET|POST /compare`, `GET /history`, `GET /ndvi-overlay` (PNG), `GET /true-color` (PNG)
- **Monitoring (`/monitoring`)**
  - `GET /monitoring`, `GET /monitoring/{id}`, `POST /monitoring/{id}/review`
- **Field & Trees (`/field`, `/trees`)**
  - `POST /field/trees/record`, `POST /field/trees/{tag}/verify`, `GET /field/records`, `GET /field/records/{id}`
  - `POST /trees`, `GET /trees`, `GET /trees/{id}`, `GET /trees/{id}/history`, `PUT /trees/{id}`
- **Evidence (`/evidence`)**
  - `POST /evidence/upload`, `GET /evidence`, `GET /evidence/{id}`, `GET /evidence/{id}/download`, `POST /evidence/{id}/verify`
- **Compliance (`/compliance/{projectId}`)**
  - `GET /compliance/{projectId}`, `GET /compliance/{projectId}/obligations`, `GET /compliance/{projectId}/history`
- **Mitigation Actions (`/actions`)**
  - `GET /actions`, `POST /actions`, `GET /actions/{id}`, `PATCH /actions/{id}`
- **Reports (`/reports/{projectId}`)**
  - `GET /reports/{projectId}/summary`, `GET /reports/{projectId}/compliance`, `GET /reports/{projectId}/evidence`, `GET /reports/{projectId}/export` (PDF)
- **Audit (`/audit`)**
  - `GET /audit`
- **Phase 1 Document Intelligence (`/documents`, `/coordinates`, `/obligations`)**
  - `POST /documents/upload`, `GET /documents`, `GET /documents/{id}`, `GET /documents/{id}/download`, `GET /documents/{id}/status`, `POST /documents/{id}/process`, `GET|PUT /documents/{id}/extraction`, `GET /documents/{id}/pages`, `GET /documents/{id}/coordinates`, `GET /documents/{id}/obligations`, `POST /documents/{id}/review`, `POST /documents/{id}/approve`, `POST /coordinates/{id}/approve`, `POST /obligations/{id}/approve|reject`
- **Phase 2 Project Geospatial (`/projects/{id}/geospatial`)**
  - `POST /process`, `GET|POST /coordinates`, `GET /geometries`, `POST /import`, `POST /boundary/generate`, `POST /boundary/validate`, `PUT /boundary`, `POST /boundary/submit`, `POST /boundary/approve`, `POST /boundary/reject`, `GET /boundary/history`
- **Phase 3 Spatial Baselines (`/projects/{id}/spatial-baselines`)**
  - `POST /`, `GET /`, `GET /{baselineId}`, `GET /{baselineId}/history`, `POST /{baselineId}/submit`, `POST /{baselineId}/approve`, `POST /{baselineId}/reject`
- **Phase 4 Satellite Intelligence (`/projects/{id}/satellite`)**
  - `POST /search`, `GET /observations`, `POST /observations/{obsId}/acquire`, `GET /jobs`, `GET /assets`

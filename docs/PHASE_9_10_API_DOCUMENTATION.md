# RITAM — Phase 9 & 10 API Documentation

## Phase 9
- `GET /api/v1/reports` | `POST /api/v1/reports/generate` | `GET /api/v1/reports/{id}` | `GET /api/v1/reports/{id}/download`
- `POST /api/v1/reports/{id}/submit-review` | `POST /api/v1/reports/{id}/approve` | `POST /api/v1/reports/{id}/reject` | `POST /api/v1/reports/{id}/archive`
- `GET/POST /api/v1/reports/templates`
- `GET/POST /api/v1/departments` | `GET/POST /api/v1/departments/{id}/officers`
- `GET/POST /api/v1/communications` | `POST /api/v1/communications/{id}/submit|approve|dispatch|acknowledge` | `GET /api/v1/communications/{id}/letter.pdf`
- `GET /api/v1/notifications`

## Phase 10
- `GET /api/v1/digital-twin/projects/{projectId}`
- `GET /api/v1/digital-twin/projects/{projectId}/timeline` | `/lifecycle`
- `POST /api/v1/digital-twin/projects/{projectId}/lifecycle-events`
- `GET /api/v1/digital-twin/projects/{projectId}/metrics` | `/environmental-history`
- `GET /api/v1/digital-twin/projects/{projectId}/compliance` | `/inspections` | `/risks` | `/spatial-layers` | `/reports`
- `GET/POST /api/v1/digital-twin/projects/{projectId}/snapshots`

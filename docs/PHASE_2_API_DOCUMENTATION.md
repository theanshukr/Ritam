# RITAM — Phase 2 API Documentation

Base Path: `/api/v1/projects/{id}/geospatial`

- `POST /process` — Run Coordinate Intelligence & candidate boundary generation
- `GET /coordinates` — List project coordinates (including Phase 1 extracted + manual)
- `POST /coordinates` — Parse & add manual coordinate (Decimal, DMS, DDM, UTM)
- `GET /geometries` — Fetch approved boundary, candidate version, and review status
- `POST /import` — Multipart upload for `.kml`, `.kmz`, `.geojson`
- `POST /boundary/generate` — Generate candidate geometry from ordered vertices
- `POST /boundary/validate` — Validate GeoJSON geometry + return warnings & repair suggestion
- `PUT /boundary` — Save manual draw/edit as new `ProjectGeometryVersion`
- `POST /boundary/submit` — Submit candidate geometry for authority approval
- `POST /boundary/approve` — (`ADMIN`/`AUTHORITY`) Approve & persist to `projects.boundary`
- `POST /boundary/reject` — (`ADMIN`/`AUTHORITY`) Reject with `rejection_reason`
- `GET /boundary/history` — Full version, review, and source audit history

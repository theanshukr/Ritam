# RITAM — Phase 5 API Reference

Base Path: `/api/v1/projects/{projectId}/environmental-changes`

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/v1/environmental-changes/overview` | Cross-project tenant-isolated overview KPIs |
| `POST` | `/` | Create change assessment (requires APPROVED geometry & baseline) |
| `GET` | `/` | List assessments for project |
| `POST` | `/{assessmentId}/process` | Run deterministic raster/NDVI change detection + AI interpretation |
| `GET` | `/{assessmentId}` | Get assessment summary |
| `GET` | `/{assessmentId}/status` | Get processing & review status |
| `GET` | `/{assessmentId}/metrics` | Get NDVI/NDWI/area change metrics |
| `GET` | `/{assessmentId}/zones` | Get GeoJSON spatial change zones |
| `GET` | `/{assessmentId}/comparisons` | Get temporal window comparisons |
| `GET` | `/{assessmentId}/indicators` | Get combined environmental indicators |
| `GET` | `/{assessmentId}/observations` | Get linked satellite observations |
| `GET` | `/{assessmentId}/raster-assets` | Get stored output raster asset metadata |
| `GET` | `/{assessmentId}/ai-interpretation` | Get Qwen3-VL-2B (or fallback) interpretation |
| `POST` | `/{assessmentId}/submit` | Submit assessment for authority review |
| `POST` | `/{assessmentId}/approve` | Approve assessment (`ADMIN` / `AUTHORITY` only) |
| `POST` | `/{assessmentId}/reject` | Reject assessment (`ADMIN` / `AUTHORITY` only) |
| `GET` | `/{assessmentId}/history` | Get review audit history |

# RITAM — Phase 6 API Reference

Base Path: `/api/v1/projects/{projectId}/risk-intelligence`

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/` | Create and calculate project risk assessment |
| `GET` | `/` | List risk assessments for project |
| `POST` | `/{assessmentId}/calculate` | Recalculate risk assessment |
| `GET` | `/{assessmentId}` | Get assessment summary |
| `GET` | `/{assessmentId}/summary` | Get assessment summary + AI interpretation |
| `GET` | `/{assessmentId}/obligations` | Get obligation-level fulfilment & risk breakdown |
| `GET` | `/{assessmentId}/factors` | Get risk contributors |
| `GET` | `/{assessmentId}/recommendations` | Get deterministic & advisory recommendations |
| `GET` | `/{assessmentId}/evidence` | Get linked evidence provenance records |
| `GET` | `/{assessmentId}/evidence-gaps` | Get identified evidence gaps |
| `GET` | `/{assessmentId}/ai-interpretation` | Get Qwen3-VL-2B (or fallback) explanation |
| `GET` | `/alerts` | List project risk alerts |
| `PATCH` | `/alerts/{alertId}` | Update alert status (`ACKNOWLEDGED`, `RESOLVED`, etc.) |
| `POST` | `/{assessmentId}/submit` | Submit assessment for review |
| `POST` | `/{assessmentId}/approve` | Approve assessment (`ADMIN` / `AUTHORITY` only) |
| `POST` | `/{assessmentId}/reject` | Reject assessment (`ADMIN` / `AUTHORITY` only) |
| `GET` | `/{assessmentId}/history` | Get review audit history |

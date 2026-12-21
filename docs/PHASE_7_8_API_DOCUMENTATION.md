# RITAM — Phase 7 & 8 API Documentation

## Phase 7 Endpoints
- `POST /api/v1/projects/{projectId}/field-inspections` — Create inspection
- `GET /api/v1/projects/{projectId}/field-inspections` — List inspections
- `POST /api/v1/projects/{projectId}/field-inspections/{inspectionId}/assign` — Assign inspector (`ADMIN`/`AUTHORITY`)
- `PATCH /api/v1/projects/{projectId}/field-inspections/{inspectionId}/status` — Update status
- `GET /api/v1/projects/{projectId}/evidence-vault` — Search vault (`evidenceType`, `verificationStatus`, `obligationId`)
- `POST /api/v1/evidence/{evidenceId}/validate` — SHA-256 + duplicate + GPS/boundary validation
- `POST /api/v1/evidence/{evidenceId}/vision-analyze` — Run RT-DETR + SAM 2.1 analysis
- `GET /api/v1/evidence/{evidenceId}/vision-analysis` — Retrieve persisted vision results
- `POST /api/v1/evidence/{evidenceId}/link-obligation` — Link evidence to obligation
- `POST /api/v1/evidence/{evidenceId}/authority-review` — Authority verify/reject (`ADMIN`/`AUTHORITY`)
- `GET /api/v1/evidence/{evidenceId}/history` — Verification audit history

## Phase 8 Endpoints
- `POST /api/v1/projects/{projectId}/compliance-decisions` — Generate deterministic compliance assessment
- `GET /api/v1/projects/{projectId}/compliance-decisions` — List assessments
- `GET /api/v1/projects/{projectId}/compliance-decisions/{assessmentId}/obligations` — Obligation-wise compliance results
- `GET /api/v1/projects/{projectId}/compliance-decisions/{assessmentId}/evidence` — Cross-phase evidence provenance
- `POST /api/v1/projects/{projectId}/compliance-decisions/{assessmentId}/decide` — Authority ruling (`ADMIN`/`AUTHORITY`) + optional gap inspection dispatch
- `POST /api/v1/projects/{projectId}/compliance-decisions/{assessmentId}/corrective-actions` — Create corrective action (`ADMIN`/`AUTHORITY`)
- `GET /api/v1/projects/{projectId}/compliance-decisions/{assessmentId}/corrective-actions` — List corrective actions
- `PATCH /api/v1/projects/{projectId}/compliance-decisions/corrective-actions/{actionId}` — Update corrective action status
- `GET /api/v1/projects/{projectId}/compliance-decisions/{assessmentId}/history` — Decision audit history
- `GET /api/v1/projects/{projectId}/compliance-decisions/{assessmentId}/report.pdf` — Download PDF report

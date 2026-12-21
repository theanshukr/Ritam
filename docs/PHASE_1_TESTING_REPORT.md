# RITAM — Phase 1 Testing Report

## Executed Automated Tests
1. **Java Spring Boot (`cd backend-java && mvn -B test`):**
   - `DocumentIntelligencePipelineTest`: **1 passed, 0 failed** (Digital PDF -> `PDFBOX_DIGITAL` skipping OCR; Scanned PDF -> `PADDLE_OCR`; Qwen extraction of project, tender holder, vegetation, deadlines, 2 independent obligations, contradictions, missing info; DMS + decimal coordinate extraction; OrgB `403` tenant isolation; edit project info; approve/reject obligations & promotion to `environmental_obligations`; authoritative geometry + final approval).
   - `EndToEndWorkflowIntegrationTest`: **1 passed, 0 failed**.
   - `GeoJsonAndHashUtilTest`: **3 passed, 0 failed**.
   - `ComplianceCalculationsTest`: **2 passed, 0 failed**.
   - `JwtTokenProviderTest`: **3 passed, 0 failed**.
   - **Total Java:** **10 tests run, 0 failures, 0 errors, 0 skipped (`BUILD SUCCESS` in 29.41s).**
2. **React Frontend (`cd frontend && npm run build`):**
   - **PASSED** (`2170 modules transformed`, built in `1.36s`).
3. **Python Qwen Adapter (`cd ai/ritam-doc-ai && python -m pytest tests/ -q`):**
   - Executed separately (see command output).

## Live Service Note
- `DocumentIntelligencePipelineTest` mocks `PaddleOcrClient`, `QwenDocumentClient`, and `ObjectStorageService` in the H2 `test` profile. Running live inference requires starting `ordexa/ocr-service` (`:8091`), `ai/ritam-doc-ai` (`:8093`), PostgreSQL/PostGIS, and MinIO.

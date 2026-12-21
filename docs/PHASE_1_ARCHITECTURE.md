# RITAM — Phase 1 Architecture (AI Document Intelligence)

```text
Environmental PDF / KML / GeoJSON
   │
   ▼
Spring Boot DocumentController (/api/v1/documents/upload)
   │  (Auth, SHA-256, 50MB limit, MinIO streaming upload)
   ▼
DocumentProcessingOrchestrator (@Async State Machine)
   ├──► Digital Pages  ──► Apache PDFBox (PDFBOX_DIGITAL)
   └──► Scanned Pages  ──► PDFRenderer (200 DPI PNG) ──► Existing PaddleOCR (:8091 /extract)
   │
   ▼  Page-Aware Normalized Text
Existing Qwen3-VL-2B-Instruct Adapter (ai/ritam-doc-ai :8093 /extract-document)
   │  (Overlapping page chunks, prompt-injection-resistant JSON schema)
   ▼
GeospatialIntelligenceService + Validation Engine
   │  (DMS + Decimal regex + Qwen candidates -> CRS check -> PostGIS EPSG:4326)
   ▼
Human Approval Interface (React DocumentIntelligenceView.jsx)
   │  (Separate approvals: Extraction, Project Info, Geometry, Obligations)
   ▼
Authoritative PostgreSQL / PostGIS (projects, environmental_obligations)
```

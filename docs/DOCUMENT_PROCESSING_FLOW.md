# RITAM — Document Processing Flow

1. **Upload (`POST /api/v1/documents/upload`):** Validates extension/size (max 50 MB), computes SHA-256, streams to MinIO, persists `project_documents` (`UPLOADED`) and `document_processing_jobs`, and enqueues `@Async` processing.
2. **State Machine:** `UPLOADED -> QUEUED -> EXTRACTING_TEXT -> OCR_PROCESSING -> AI_ANALYSIS -> GEO_EXTRACTION -> VALIDATING -> REVIEW_PENDING -> APPROVED` (or `FAILED` with error message and retry count).
3. **Hybrid PDF Parsing (`PdfDocumentProcessor`):**
   - Digital pages (`>= 40` non-whitespace chars via PDFBox `PDFTextStripper`) -> `PDFBOX_DIGITAL` (avoids redundant OCR).
   - Scanned pages -> rendered at 200 DPI PNG via PDFBox `PDFRenderer` and routed to existing PaddleOCR (`http://127.0.0.1:8091/extract`).
4. **Traceability:** Every `document_pages` row stores `page_number`, `extraction_method`, `ocr_confidence`, `bounding_boxes_json`, `tables_json`, and `rotation_degrees`.

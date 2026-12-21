# RITAM — PaddleOCR Integration

- **Service Reused:** Existing `ordexa/ocr-service` FastAPI microservice at `http://127.0.0.1:8091`.
- **Models on Disk:** Pre-downloaded PP-OCRv5 (`PP-OCRv5_mobile_det`, `PP-OCRv5_server_det`, `en_PP-OCRv5_mobile_rec`, `devanagari_PP-OCRv5_mobile_rec`, `PP-LCNet_x1_0_textline_ori`).
- **Java Client:** `HttpPaddleOcrClient` (`backend-java`) posts `multipart/form-data` (`file`, `documentId`, `sourceType=ENVIRONMENTAL_DOCUMENT`, `language=en`, `preprocessingEnabled=true`) to `/extract` and maps `rawText`, `overallConfidence`, `lines[]` (`text`, `confidence`, `bbox`), and `requiresReview`.

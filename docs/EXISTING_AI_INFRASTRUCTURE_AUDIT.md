# RITAM — Existing AI Infrastructure Audit

**Audit Date:** 2026-12-21  
**Scope:** Local repositories (`RITAM`, `ordexa`, `NEXUS`, `SIH`), HuggingFace/PaddleX caches, and `.meghastra-models`.

---

## 1. Discovered PaddleOCR Infrastructure

- **Location:** `C:\Users\MANIK MEHRA\ordexa\ocr-service`
- **Framework:** FastAPI (`app/main.py`, `app/engine.py`, `app/config.py`, `app/preprocessing.py`, `app/schemas.py`)
- **Default Endpoint:** `http://127.0.0.1:8091`
  - `GET /health`, `GET /ready`
  - `POST /extract` (`multipart/form-data`: `file`, `documentId`, `sourceType`, `language`, `preprocessingEnabled`)
- **Pre-Downloaded Models (`ordexa/ocr-service/models/official_models/` & `~/.cache/huggingface/hub/`):**
  - `PP-OCRv5_mobile_det`, `PP-OCRv5_server_det`
  - `en_PP-OCRv5_mobile_rec`, `devanagari_PP-OCRv5_mobile_rec` (English + Devanagari/Hindi)
  - `PP-LCNet_x1_0_textline_ori` (textline orientation)
- **Output Schema (`OcrExtractionResponse`):** Returns `rawText`, `lines[]` (`text`, `confidence`, `bbox`), `overallConfidence`, `requiresReview`, `imageWidth`, `imageHeight`, `modelVersion`, `deviceUsed`.
- **Hardware & Preprocessing:** `device_preference=auto` (GPU/CPU), OpenCV denoise + CLAHE + sharpen + upscale (`upscale_min_side=720`), `max_file_bytes=8MB`.

---

## 2. Discovered Qwen Model & Inference Infrastructure

### Primary Vision-Language Service (`ordexa/ai-service`)
- **Location:** `C:\Users\MANIK MEHRA\ordexa\ai-service`
- **Model Name & Version:** `Qwen/Qwen3-VL-2B-Instruct`
- **Model Snapshot Directory:** `C:\Users\MANIK MEHRA\ordexa\ai-service\models\models--Qwen--Qwen3-VL-2B-Instruct\snapshots\89644892e4d85e24eaac8bacfd4f463576704203`
- **Architecture:** `Qwen3VLForConditionalGeneration` (Transformers + `AutoProcessor`, supports **multimodal image+text** and text-only inference)
- **Quantization:** `auto` -> `nf4_4bit` (`BitsAndBytesConfig` 4-bit NF4 on CUDA), with `fp16` / `bf16` / `cpu_fp32` fallback
- **Default Endpoint:** `http://127.0.0.1:8092` (`GET /health`, `GET /ready`, `POST /analyze`)
- **Note on Existing `/analyze` Endpoint:** `ordexa/ai-service` `/analyze` is coupled to ORDEXA's e-commerce order extraction schema (`ExtractedOrderPayloadDto`). It does not expose a generic environmental document extraction schema.

### Secondary Local GGUF Runtime (`.meghastra-models`)
- **Location:** `C:\Users\MANIK MEHRA\.meghastra-models`
- **Model File:** `weights\Qwen3-4B-Q4_K_M.gguf` (`Qwen/Qwen3-4B-GGUF`, Q4_K_M quantization)
- **Inference Server:** `llama-cpp\llama-server.exe` (Vulkan GPU-accelerated OpenAI-compatible `/v1/chat/completions`)

---

## 3. Integration Strategy for RITAM (Zero New Model Downloads)

1. **Digital vs. Scanned PDF Routing (Java Spring Boot):**
   - `PdfDocumentProcessor` uses **Apache PDFBox** (`pdfbox 3.0.3`, already in `backend-java/pom.xml`) to inspect each page of an uploaded PDF.
   - Pages with reliable digital text (`>= 40` non-whitespace chars and low garbage ratio) are extracted directly via PDFBox with `extractionMethod = "PDFBOX_DIGITAL"`.
   - Scanned/image-only pages are rendered to PNG via PDFBox `PDFRenderer` and sent to the existing **PaddleOCR** service (`POST http://127.0.0.1:8091/extract`), preserving line-level bounding boxes, OCR confidence, and `extractionMethod = "PADDLE_OCR"`.
2. **Qwen Document Intelligence (`ai/ritam-doc-ai/`):**
   - A thin FastAPI service in `ai/ritam-doc-ai/` (`port 8093`) reuses the **existing local `Qwen/Qwen3-VL-2B-Instruct` snapshot** (`local_files_only=True`, pointing `HF_HOME` to `C:\Users\MANIK MEHRA\ordexa\ai-service\models`) or an OpenAI-compatible `llama-server` (`Qwen3-4B-Q4_K_M.gguf`) if configured, with zero model downloads.
   - Exposes `POST /extract-document` accepting page-aware normalized text sections and returning the strict RITAM JSON schema (Project, Geography, Vegetation, Tree-Felling, Compensatory Plantation, Survival, Deadlines, Obligations, Regulatory References, Missing Information, Contradictions).
3. **Java Spring Boot Orchestrator (`backend-java`):**
   - Manages upload -> MinIO -> SHA-256 -> async job state machine -> PDFBox/PaddleOCR -> Document Normalizer -> Qwen extraction -> Java Validation Engine -> Geospatial Intelligence Engine -> Human Review & Authority Approval -> PostgreSQL/PostGIS.

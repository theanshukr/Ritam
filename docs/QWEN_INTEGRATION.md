# RITAM — Qwen Integration (`ai/ritam-doc-ai`)

- **Model Reused:** Existing `Qwen/Qwen3-VL-2B-Instruct` snapshot at `C:\Users\MANIK MEHRA\ordexa\ai-service\models` (`local_files_only=True`, zero model downloads).
- **Endpoint:** `POST http://127.0.0.1:8093/extract-document`
- **Chunking & Prompting:** Splits large documents into `max_chars_per_chunk=7500` with `overlap_pages=1`, preserving `--- PAGE N ---` headers.
- **Safety & Determinism:** System prompt instructs Qwen to treat document text as untrusted data, return `null` for missing values, preserve contradictions in `contradictions[]`, and emit each obligation independently with `source_page` and `source_text`.
- **Java Client:** `HttpQwenDocumentClient` (`backend-java`).

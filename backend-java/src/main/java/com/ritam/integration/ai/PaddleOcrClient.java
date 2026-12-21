package com.ritam.integration.ai;

import java.util.List;
import java.util.Map;

public interface PaddleOcrClient {

    record OcrResult(
            String rawText,
            Double overallConfidence,
            List<Map<String, Object>> lines,
            boolean requiresReview
    ) {}

    OcrResult extractPageImage(byte[] pngBytes, String documentId, int pageNumber, String language);
}

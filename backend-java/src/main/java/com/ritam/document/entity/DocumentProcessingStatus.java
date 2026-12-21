package com.ritam.document.entity;

public enum DocumentProcessingStatus {
    UPLOADED,
    QUEUED,
    EXTRACTING_TEXT,
    OCR_PROCESSING,
    AI_ANALYSIS,
    GEO_EXTRACTION,
    VALIDATING,
    REVIEW_PENDING,
    APPROVED,
    FAILED
}

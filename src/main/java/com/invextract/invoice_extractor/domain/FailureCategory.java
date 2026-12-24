package com.invextract.invoice_extractor.domain;

public enum FailureCategory {
    INVALID_UPLOAD,
    OCR_FAILURE,
    AI_FAILURE,
    VALIDATION_FAILURE,
    STORAGE_FAILURE,
    TIMEOUT
}

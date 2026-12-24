package com.invextract.invoice_extractor.domain;

public enum ExtractionStatus {
    UPLOADED,
    OCR_PROCESSING,
    OCR_COMPLETE,
    AI_PROCESSING,
    EXTRACTED,
    NEEDS_REVIEW,
    REVIEWED,
    FAILED;

    public boolean canTransitionTo(ExtractionStatus target) {
        if (this == target) {
            return true;
        }
        return switch (this) {
            case UPLOADED -> target == OCR_PROCESSING || target == OCR_COMPLETE || target == FAILED;
            case OCR_PROCESSING -> target == OCR_COMPLETE || target == FAILED;
            case OCR_COMPLETE -> target == AI_PROCESSING || target == EXTRACTED || target == NEEDS_REVIEW || target == FAILED;
            case AI_PROCESSING -> target == EXTRACTED || target == NEEDS_REVIEW || target == FAILED;
            case EXTRACTED -> target == NEEDS_REVIEW || target == REVIEWED || target == OCR_PROCESSING || target == AI_PROCESSING || target == FAILED;
            case NEEDS_REVIEW -> target == REVIEWED || target == OCR_PROCESSING || target == AI_PROCESSING || target == FAILED;
            case REVIEWED -> target == NEEDS_REVIEW || target == OCR_PROCESSING || target == AI_PROCESSING || target == FAILED;
            case FAILED -> target == OCR_PROCESSING || target == AI_PROCESSING;
        };
    }
}

package com.invextract.invoice_extractor.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExtractionStatusTest {

    @Test
    void testValidTransitions() {
        assertTrue(ExtractionStatus.UPLOADED.canTransitionTo(ExtractionStatus.OCR_PROCESSING));
        assertTrue(ExtractionStatus.OCR_PROCESSING.canTransitionTo(ExtractionStatus.OCR_COMPLETE));
        assertTrue(ExtractionStatus.OCR_COMPLETE.canTransitionTo(ExtractionStatus.AI_PROCESSING));
        assertTrue(ExtractionStatus.AI_PROCESSING.canTransitionTo(ExtractionStatus.EXTRACTED));
        assertTrue(ExtractionStatus.AI_PROCESSING.canTransitionTo(ExtractionStatus.NEEDS_REVIEW));
        assertTrue(ExtractionStatus.EXTRACTED.canTransitionTo(ExtractionStatus.NEEDS_REVIEW));
        assertTrue(ExtractionStatus.NEEDS_REVIEW.canTransitionTo(ExtractionStatus.REVIEWED));
        assertTrue(ExtractionStatus.UPLOADED.canTransitionTo(ExtractionStatus.FAILED));
        assertTrue(ExtractionStatus.OCR_PROCESSING.canTransitionTo(ExtractionStatus.FAILED));
        assertTrue(ExtractionStatus.AI_PROCESSING.canTransitionTo(ExtractionStatus.FAILED));
    }

    @Test
    void testInvalidTransitions() {
        assertFalse(ExtractionStatus.UPLOADED.canTransitionTo(ExtractionStatus.REVIEWED));
        assertFalse(ExtractionStatus.OCR_PROCESSING.canTransitionTo(ExtractionStatus.REVIEWED));
    }
}

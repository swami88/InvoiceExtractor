package com.invextract.invoice_extractor.port;

public record ExtractedEvidence(
        String fieldName,
        String extractedValue,
        String ocrSnippet,
        String ocrRegionId,
        Double confidenceScore,
        String reviewStatus
) {
}

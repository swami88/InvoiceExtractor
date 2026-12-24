package com.invextract.invoice_extractor.dto;

public record FieldEvidenceDto(
        Long id,
        String fieldName,
        String extractedValue,
        String ocrSnippet,
        String ocrRegionId,
        Double confidenceScore,
        String reviewStatus
) {
}

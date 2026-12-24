package com.invextract.invoice_extractor.dto;

public record ReprocessRequestDto(
        String modelVersion,
        String promptVersion
) {
}

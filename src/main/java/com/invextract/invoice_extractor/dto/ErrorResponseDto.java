package com.invextract.invoice_extractor.dto;

import java.time.Instant;
import java.util.Map;

public record ErrorResponseDto(
        String correlationId,
        String errorCode,
        String message,
        Instant timestamp,
        Map<String, Object> details
) {
}

package com.invextract.invoice_extractor.dto;

import java.time.Instant;

public record ReviewAuditDto(
        Long id,
        String changedField,
        String previousValue,
        String newValue,
        String notes,
        String modifiedBy,
        Instant modifiedAt
) {
}

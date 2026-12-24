package com.invextract.invoice_extractor.dto;

import java.math.BigDecimal;

public record LineItemDto(
        Long id,
        String itemCode,
        String description,
        BigDecimal quantity,
        BigDecimal unitPrice,
        BigDecimal taxAmount,
        BigDecimal lineTotal
) {
}

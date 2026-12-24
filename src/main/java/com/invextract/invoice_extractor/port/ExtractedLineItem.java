package com.invextract.invoice_extractor.port;

import java.math.BigDecimal;

public record ExtractedLineItem(
        String itemCode,
        String description,
        BigDecimal quantity,
        BigDecimal unitPrice,
        BigDecimal taxAmount,
        BigDecimal lineTotal
) {
}

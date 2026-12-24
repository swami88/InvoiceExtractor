package com.invextract.invoice_extractor.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ReviewUpdateRequestDto(
        String invoiceNumber,
        LocalDate invoiceDate,
        LocalDate dueDate,
        String currency,
        BigDecimal subtotal,
        BigDecimal taxAmount,
        BigDecimal totalAmount,
        String paymentTerms,
        String vendorName,
        String vendorAddress,
        String vendorTaxId,
        String reviewerNotes,
        String reviewerName
) {
}

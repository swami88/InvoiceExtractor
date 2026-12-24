package com.invextract.invoice_extractor.port;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ExtractedInvoice(
        String invoiceNumber,
        LocalDate invoiceDate,
        LocalDate dueDate,
        String currency,
        BigDecimal subtotal,
        BigDecimal taxAmount,
        BigDecimal totalAmount,
        String paymentTerms,
        ExtractedVendor vendor,
        List<ExtractedLineItem> lineItems
) {
}

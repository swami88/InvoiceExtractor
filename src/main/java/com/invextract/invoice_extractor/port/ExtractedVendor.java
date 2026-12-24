package com.invextract.invoice_extractor.port;

public record ExtractedVendor(
        String name,
        String address,
        String taxId,
        String email,
        String phone
) {
}

package com.invextract.invoice_extractor.dto;

public record VendorDto(
        String name,
        String address,
        String taxId,
        String email,
        String phone
) {
}

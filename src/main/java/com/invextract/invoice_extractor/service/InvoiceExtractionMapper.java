package com.invextract.invoice_extractor.service;

import com.invextract.invoice_extractor.domain.InvoiceData;
import com.invextract.invoice_extractor.domain.InvoiceExtraction;
import com.invextract.invoice_extractor.domain.InvoiceLineItem;
import com.invextract.invoice_extractor.domain.VendorData;
import com.invextract.invoice_extractor.dto.InvoiceDto;
import com.invextract.invoice_extractor.dto.InvoiceExtractionResponseDto;
import com.invextract.invoice_extractor.dto.LineItemDto;
import com.invextract.invoice_extractor.dto.VendorDto;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

@Component
public class InvoiceExtractionMapper {

    public InvoiceExtractionResponseDto toResponseDto(InvoiceExtraction extraction) {
        if (extraction == null) {
            return null;
        }

        InvoiceDto invoiceDto = toInvoiceDto(extraction.getInvoiceData());
        return new InvoiceExtractionResponseDto(
                extraction.getId(),
                extraction.getContentHash(),
                extraction.getOriginalFileName(),
                extraction.getMimeType(),
                extraction.getFileSizeBytes(),
                extraction.getExtractedText(),
                extraction.getOcrEngine(),
                extraction.getAiModel(),
                extraction.getStatus(),
                extraction.getFailureCategory(),
                extraction.getErrorMessage(),
                extraction.getSchemaVersion(),
                extraction.getCorrelationId(),
                extraction.getCreatedAt(),
                extraction.getUpdatedAt(),
                invoiceDto,
                extraction.getOverallConfidence()
        );
    }

    public InvoiceDto toInvoiceDto(InvoiceData data) {
        if (data == null) {
            return null;
        }
        VendorDto vendorDto = data.getVendor() != null ? toVendorDto(data.getVendor()) : null;
        List<LineItemDto> lineItemDtos = data.getLineItems() != null
                ? data.getLineItems().stream().map(this::toLineItemDto).toList()
                : Collections.emptyList();

        return new InvoiceDto(
                data.getInvoiceNumber(),
                data.getInvoiceDate(),
                data.getDueDate(),
                data.getCurrency(),
                data.getSubtotal(),
                data.getTaxAmount(),
                data.getTotalAmount(),
                data.getPaymentTerms(),
                vendorDto,
                lineItemDtos
        );
    }

    public VendorDto toVendorDto(VendorData vendor) {
        if (vendor == null) return null;
        return new VendorDto(
                vendor.getName(),
                vendor.getAddress(),
                vendor.getTaxId(),
                vendor.getEmail(),
                vendor.getPhone()
        );
    }

    public LineItemDto toLineItemDto(InvoiceLineItem item) {
        if (item == null) return null;
        return new LineItemDto(
                item.getId(),
                item.getItemCode(),
                item.getDescription(),
                item.getQuantity(),
                item.getUnitPrice(),
                item.getTaxAmount(),
                item.getLineTotal()
        );
    }

}

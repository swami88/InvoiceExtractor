package com.invextract.invoice_extractor.service;

import com.invextract.invoice_extractor.domain.ArtifactRecord;
import com.invextract.invoice_extractor.domain.FieldEvidence;
import com.invextract.invoice_extractor.domain.InvoiceData;
import com.invextract.invoice_extractor.domain.InvoiceExtraction;
import com.invextract.invoice_extractor.domain.InvoiceLineItem;
import com.invextract.invoice_extractor.domain.ReviewAudit;
import com.invextract.invoice_extractor.domain.VendorData;
import com.invextract.invoice_extractor.dto.ArtifactRecordDto;
import com.invextract.invoice_extractor.dto.FieldEvidenceDto;
import com.invextract.invoice_extractor.dto.InvoiceDto;
import com.invextract.invoice_extractor.dto.InvoiceExtractionResponseDto;
import com.invextract.invoice_extractor.dto.LineItemDto;
import com.invextract.invoice_extractor.dto.ReviewAuditDto;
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
        List<FieldEvidenceDto> evidenceDtos = extraction.getFieldEvidences() != null
                ? extraction.getFieldEvidences().stream().map(this::toEvidenceDto).toList()
                : Collections.emptyList();

        List<ArtifactRecordDto> artifactDtos = extraction.getArtifacts() != null
                ? extraction.getArtifacts().stream().map(this::toArtifactDto).toList()
                : Collections.emptyList();

        List<ReviewAuditDto> auditDtos = extraction.getReviewAudits() != null
                ? extraction.getReviewAudits().stream().map(this::toAuditDto).toList()
                : Collections.emptyList();

        return new InvoiceExtractionResponseDto(
                extraction.getId(),
                extraction.getContentHash(),
                extraction.getOriginalFileName(),
                extraction.getMimeType(),
                extraction.getFileSizeBytes(),
                extraction.getStatus(),
                extraction.getFailureCategory(),
                extraction.getErrorMessage(),
                extraction.getSchemaVersion(),
                extraction.getCorrelationId(),
                extraction.getCreatedAt(),
                extraction.getUpdatedAt(),
                invoiceDto,
                evidenceDtos,
                artifactDtos,
                auditDtos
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

    public FieldEvidenceDto toEvidenceDto(FieldEvidence evidence) {
        if (evidence == null) return null;
        return new FieldEvidenceDto(
                evidence.getId(),
                evidence.getFieldName(),
                evidence.getExtractedValue(),
                evidence.getOcrSnippet(),
                evidence.getOcrRegionId(),
                evidence.getConfidenceScore(),
                evidence.getReviewStatus()
        );
    }

    public ArtifactRecordDto toArtifactDto(ArtifactRecord artifact) {
        if (artifact == null) return null;
        return new ArtifactRecordDto(
                artifact.getId(),
                artifact.getArtifactType(),
                artifact.getStorageKey(),
                artifact.getVersion(),
                artifact.getModelOrEngine(),
                artifact.getCreatedAt()
        );
    }

    public ReviewAuditDto toAuditDto(ReviewAudit audit) {
        if (audit == null) return null;
        return new ReviewAuditDto(
                audit.getId(),
                audit.getChangedField(),
                audit.getPreviousValue(),
                audit.getNewValue(),
                audit.getNotes(),
                audit.getModifiedBy(),
                audit.getModifiedAt()
        );
    }
}

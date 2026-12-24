package com.invextract.invoice_extractor.dto;

import com.invextract.invoice_extractor.domain.ExtractionStatus;
import com.invextract.invoice_extractor.domain.FailureCategory;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record InvoiceExtractionResponseDto(
        UUID id,
        String contentHash,
        String originalFileName,
        String mimeType,
        Long fileSizeBytes,
        ExtractionStatus status,
        FailureCategory failureCategory,
        String errorMessage,
        String schemaVersion,
        String correlationId,
        Instant createdAt,
        Instant updatedAt,
        InvoiceDto invoice,
        List<FieldEvidenceDto> fieldEvidences,
        List<ArtifactRecordDto> artifacts,
        List<ReviewAuditDto> reviewAudits
) {
}

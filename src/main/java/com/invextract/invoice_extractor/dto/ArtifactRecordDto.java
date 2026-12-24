package com.invextract.invoice_extractor.dto;

import com.invextract.invoice_extractor.domain.ArtifactType;
import java.time.Instant;

public record ArtifactRecordDto(
        Long id,
        ArtifactType artifactType,
        String storageKey,
        String version,
        String modelOrEngine,
        Instant createdAt
) {
}

package com.invextract.invoice_extractor.port;

import java.util.List;

public record AiExtractionResult(
        ExtractedInvoice invoice,
        List<ExtractedEvidence> evidences,
        String rawRequestJson,
        String rawResponseJson,
        String modelName,
        Double overallConfidence
) {
}

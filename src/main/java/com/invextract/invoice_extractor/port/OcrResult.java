package com.invextract.invoice_extractor.port;

import java.util.List;

public record OcrResult(
        String fullText,
        List<OcrBlock> blocks,
        double overallConfidence,
        String engineVersion
) {
}

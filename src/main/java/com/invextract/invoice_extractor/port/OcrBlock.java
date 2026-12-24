package com.invextract.invoice_extractor.port;

import java.util.List;

public record OcrBlock(
        String blockId,
        String text,
        int left,
        int top,
        int width,
        int height,
        double confidence,
        List<OcrWord> words
) {
}

package com.invextract.invoice_extractor.port;

public record OcrWord(
        String text,
        int left,
        int top,
        int width,
        int height,
        double confidence
) {
}

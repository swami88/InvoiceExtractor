package com.invextract.invoice_extractor.port;

public interface OcrPort {

    OcrResult processImage(byte[] imageBytes, String mimeType);
}

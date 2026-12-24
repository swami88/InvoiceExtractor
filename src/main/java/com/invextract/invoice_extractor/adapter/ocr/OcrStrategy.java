package com.invextract.invoice_extractor.adapter.ocr;

import com.invextract.invoice_extractor.port.OcrResult;

public interface OcrStrategy {

    boolean supports(String mimeType);

    OcrResult process(byte[] content, String mimeType);
}

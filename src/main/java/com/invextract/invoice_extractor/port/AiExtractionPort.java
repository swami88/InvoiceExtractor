package com.invextract.invoice_extractor.port;

public interface AiExtractionPort {

    AiExtractionResult extractInvoice(OcrResult ocrResult, String schemaVersion);
}

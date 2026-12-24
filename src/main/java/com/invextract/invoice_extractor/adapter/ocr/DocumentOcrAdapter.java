package com.invextract.invoice_extractor.adapter.ocr;

import com.invextract.invoice_extractor.exception.OcrException;
import com.invextract.invoice_extractor.port.OcrPort;
import com.invextract.invoice_extractor.port.OcrResult;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class DocumentOcrAdapter implements OcrPort {

    private final List<OcrStrategy> strategies;

    public DocumentOcrAdapter(List<OcrStrategy> strategies) {
        this.strategies = strategies;
    }

    @Override
    public OcrResult processImage(byte[] content, String mimeType) {
        return strategies.stream()
                .filter(strategy -> strategy.supports(mimeType))
                .findFirst()
                .orElseThrow(() -> new OcrException("No OCR strategy supports MIME type: " + mimeType))
                .process(content, mimeType);
    }
}

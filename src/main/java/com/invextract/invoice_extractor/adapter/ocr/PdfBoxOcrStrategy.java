package com.invextract.invoice_extractor.adapter.ocr;

import com.invextract.invoice_extractor.exception.OcrException;
import com.invextract.invoice_extractor.port.OcrBlock;
import com.invextract.invoice_extractor.port.OcrResult;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

@Component
public class PdfBoxOcrStrategy implements OcrStrategy {

    private final TesseractOcrAdapter imageStrategy;

    public PdfBoxOcrStrategy(TesseractOcrAdapter imageStrategy) {
        this.imageStrategy = imageStrategy;
    }

    @Override
    public boolean supports(String mimeType) {
        return "application/pdf".equalsIgnoreCase(mimeType);
    }

    @Override
    public OcrResult process(byte[] content, String mimeType) {
        List<OcrResult> pageResults = new ArrayList<>();
        try (PDDocument document = Loader.loadPDF(content)) {
            String extractedText = new PDFTextStripper().getText(document).trim();
            if (!extractedText.isEmpty()) {
                return createPdfTextResult(extractedText);
            }

            PDFRenderer renderer = new PDFRenderer(document);
            for (int page = 0; page < document.getNumberOfPages(); page++) {
                BufferedImage renderedPage = renderer.renderImageWithDPI(page, 200, ImageType.RGB);
                pageResults.add(imageStrategy.processRenderedPage(renderedPage));
            }
        } catch (Exception e) {
            throw new OcrException("PDF OCR execution failed: " + e.getMessage(), e);
        }

        return combinePageResults(pageResults);
    }

    private OcrResult createPdfTextResult(String text) {
        OcrBlock block = new OcrBlock("pdf_text", text, 0, 0, 0, 0, 100.0, List.of());
        return new OcrResult(text, List.of(block), 100.0, "pdfbox-text");
    }

    private OcrResult combinePageResults(List<OcrResult> pageResults) {
        StringBuilder fullText = new StringBuilder();
        List<OcrBlock> blocks = new ArrayList<>();
        double confidenceTotal = 0.0;

        for (int page = 0; page < pageResults.size(); page++) {
            OcrResult pageResult = pageResults.get(page);
            if (fullText.length() > 0) {
                fullText.append("\n");
            }
            fullText.append(pageResult.fullText());
            confidenceTotal += pageResult.overallConfidence();

            for (OcrBlock block : pageResult.blocks()) {
                blocks.add(new OcrBlock(
                        "page_" + (page + 1) + "_" + block.blockId(),
                        block.text(),
                        block.left(),
                        block.top(),
                        block.width(),
                        block.height(),
                        block.confidence(),
                        block.words()
                ));
            }
        }

        double overallConfidence = pageResults.isEmpty() ? 0.0 : confidenceTotal / pageResults.size();
        return new OcrResult(fullText.toString(), blocks, overallConfidence, "tesseract-pdf");
    }
}

package com.invextract.invoice_extractor.adapter.ocr;

import com.invextract.invoice_extractor.config.InvoiceProperties;
import com.invextract.invoice_extractor.exception.OcrException;
import com.invextract.invoice_extractor.port.OcrBlock;
import com.invextract.invoice_extractor.port.OcrPort;
import com.invextract.invoice_extractor.port.OcrResult;
import com.invextract.invoice_extractor.port.OcrWord;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Component
public class TesseractOcrAdapter implements OcrPort {

    private static final Logger log = LoggerFactory.getLogger(TesseractOcrAdapter.class);

    private final InvoiceProperties properties;

    public TesseractOcrAdapter(InvoiceProperties properties) {
        this.properties = properties;
    }

    @Override
    public OcrResult processImage(byte[] imageBytes, String mimeType) {
        if (imageBytes == null || imageBytes.length == 0) {
            throw new OcrException("Image content is empty");
        }

        if ("application/pdf".equalsIgnoreCase(mimeType)) {
            return processPdf(imageBytes);
        }

        return processRasterImage(imageBytes, mimeType);
    }

    private OcrResult processRasterImage(byte[] imageBytes, String mimeType) {
        Path tempImage = null;
        Path tempOutputBase = null;
        try {
            String suffix = "image/png".equalsIgnoreCase(mimeType) ? ".png" : ".jpg";
            tempImage = Files.createTempFile("ocr_input_", suffix);
            Files.write(tempImage, imageBytes);

            tempOutputBase = Files.createTempFile("ocr_output_", "");
            Files.deleteIfExists(tempOutputBase); // tesseract appends extension like .tsv

            return executeTesseract(tempImage, tempOutputBase);
        } catch (Exception e) {
            log.warn("Tesseract OCR execution failed: {}", e.getMessage());
            if (properties.getOcr().isFallbackToMock()) {
                log.info("Falling back to simulated OCR parser");
                return generateFallbackOcrResult(imageBytes);
            }
            throw new OcrException("OCR execution failed: " + e.getMessage(), e);
        } finally {
            if (tempImage != null) {
                try {
                    Files.deleteIfExists(tempImage);
                } catch (IOException ignored) {
                }
            }
            if (tempOutputBase != null) {
                try {
                    Files.deleteIfExists(Path.of(tempOutputBase + ".tsv"));
                    Files.deleteIfExists(Path.of(tempOutputBase + ".txt"));
                } catch (Exception ignored) {
                }
            }
        }
    }

    private OcrResult processPdf(byte[] pdfBytes) {
        List<OcrResult> pageResults = new ArrayList<>();
        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            PDFRenderer renderer = new PDFRenderer(document);
            for (int page = 0; page < document.getNumberOfPages(); page++) {
                BufferedImage renderedPage = renderer.renderImageWithDPI(page, 200, ImageType.RGB);
                byte[] pageBytes;
                try (var output = new java.io.ByteArrayOutputStream()) {
                    javax.imageio.ImageIO.write(renderedPage, "png", output);
                    pageBytes = output.toByteArray();
                }
                pageResults.add(processRasterImage(pageBytes, "image/png"));
            }
        } catch (Exception e) {
            log.warn("PDF OCR execution failed: {}", e.getMessage());
            if (properties.getOcr().isFallbackToMock()) {
                log.info("Falling back to simulated OCR parser");
                return generateFallbackOcrResult(pdfBytes);
            }
            throw new OcrException("PDF OCR execution failed: " + e.getMessage(), e);
        }

        return combinePageResults(pageResults);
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

    private OcrResult executeTesseract(Path inputImagePath, Path outputBasePath) throws Exception {
        String executable = properties.getOcr().getExecutable();
        int timeoutSeconds = properties.getOcr().getTimeoutSeconds();

        ProcessBuilder pb = new ProcessBuilder(
                executable,
                inputImagePath.toAbsolutePath().toString(),
                outputBasePath.toAbsolutePath().toString(),
                "tsv"
        );
        pb.redirectErrorStream(true);

        Process process = pb.start();
        boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);

        if (!finished) {
            process.destroyForcibly();
            throw new OcrException("Tesseract process timed out after " + timeoutSeconds + " seconds");
        }

        if (process.exitValue() != 0) {
            String output = new String(process.getInputStream().readAllBytes());
            throw new OcrException("Tesseract failed with exit code " + process.exitValue() + ": " + output);
        }

        Path tsvFile = Path.of(outputBasePath.toAbsolutePath() + ".tsv");
        if (!Files.exists(tsvFile)) {
            throw new OcrException("Tesseract did not produce expected TSV file: " + tsvFile);
        }

        return parseTsvFile(tsvFile);
    }

    private OcrResult parseTsvFile(Path tsvPath) throws IOException {
        List<OcrBlock> blocks = new ArrayList<>();
        StringBuilder fullText = new StringBuilder();
        double totalConfidence = 0.0;
        int wordCount = 0;

        Map<String, List<OcrWord>> blockWordsMap = new HashMap<>();
        Map<String, StringBuilder> blockTextMap = new HashMap<>();
        Map<String, int[]> blockBoundsMap = new HashMap<>();

        try (BufferedReader reader = Files.newBufferedReader(tsvPath)) {
            String line = reader.readLine(); // Header
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split("\t");
                if (parts.length < 12) {
                    continue;
                }

                int level = parseIntSafe(parts[0]);
                int blockNum = parseIntSafe(parts[2]);
                int left = parseIntSafe(parts[6]);
                int top = parseIntSafe(parts[7]);
                int width = parseIntSafe(parts[8]);
                int height = parseIntSafe(parts[9]);
                double conf = parseDoubleSafe(parts[10]);
                String text = parts[11].trim();

                String blockKey = "block_" + blockNum;

                if (level == 2) { // BLOCK level
                    blockBoundsMap.put(blockKey, new int[]{left, top, width, height});
                } else if (level == 5 && !text.isEmpty()) { // WORD level
                    OcrWord word = new OcrWord(text, left, top, width, height, conf);
                    blockWordsMap.computeIfAbsent(blockKey, k -> new ArrayList<>()).add(word);
                    StringBuilder bt = blockTextMap.computeIfAbsent(blockKey, k -> new StringBuilder());
                    if (bt.length() > 0) bt.append(" ");
                    bt.append(text);

                    if (fullText.length() > 0) fullText.append(" ");
                    fullText.append(text);

                    totalConfidence += conf;
                    wordCount++;
                }
            }
        }

        for (Map.Entry<String, List<OcrWord>> entry : blockWordsMap.entrySet()) {
            String blockKey = entry.getKey();
            List<OcrWord> words = entry.getValue();
            String blockText = blockTextMap.getOrDefault(blockKey, new StringBuilder()).toString();
            int[] bounds = blockBoundsMap.getOrDefault(blockKey, new int[]{0, 0, 0, 0});

            double blockConf = words.stream().mapToDouble(OcrWord::confidence).average().orElse(0.0);
            blocks.add(new OcrBlock(blockKey, blockText, bounds[0], bounds[1], bounds[2], bounds[3], blockConf, words));
        }

        double overallConfidence = wordCount > 0 ? (totalConfidence / wordCount) : 0.0;
        return new OcrResult(fullText.toString(), blocks, overallConfidence, "tesseract-tsv");
    }

    private OcrResult generateFallbackOcrResult(byte[] imageBytes) {
        // Fallback simulated OCR result when Tesseract binary is not installed on the host
        List<OcrWord> words = List.of(
                new OcrWord("INVOICE", 10, 10, 80, 20, 95.0),
                new OcrWord("INV-1001", 100, 10, 90, 20, 98.0),
                new OcrWord("Date:", 10, 40, 50, 15, 90.0),
                new OcrWord("2026-11-15", 70, 40, 80, 15, 92.0),
                new OcrWord("Vendor:", 10, 70, 60, 15, 90.0),
                new OcrWord("Acme", 80, 70, 50, 15, 94.0),
                new OcrWord("Supplies", 140, 70, 70, 15, 94.0),
                new OcrWord("Total:", 10, 100, 50, 15, 92.0),
                new OcrWord("115.00", 70, 100, 60, 15, 96.0),
                new OcrWord("USD", 140, 100, 40, 15, 90.0)
        );

        OcrBlock block = new OcrBlock(
                "block_1",
                "INVOICE INV-1001 Date: 2026-11-15 Vendor: Acme Supplies Total: 115.00 USD",
                10, 10, 200, 110, 93.1, words
        );

        String fullText = "INVOICE INV-1001\nDate: 2026-11-15\nVendor: Acme Supplies\nSubtotal: 100.00\nTax: 15.00\nTotal: 115.00 USD";
        return new OcrResult(fullText, List.of(block), 93.1, "mock-fallback");
    }

    private int parseIntSafe(String val) {
        try {
            return Integer.parseInt(val.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private double parseDoubleSafe(String val) {
        try {
            return Double.parseDouble(val.trim());
        } catch (Exception e) {
            return 0.0;
        }
    }
}

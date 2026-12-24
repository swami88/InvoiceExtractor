package com.invextract.invoice_extractor.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.invextract.invoice_extractor.config.InvoiceProperties;
import com.invextract.invoice_extractor.domain.ArtifactRecord;
import com.invextract.invoice_extractor.domain.ArtifactType;
import com.invextract.invoice_extractor.domain.ExtractionStatus;
import com.invextract.invoice_extractor.domain.FailureCategory;
import com.invextract.invoice_extractor.domain.FieldEvidence;
import com.invextract.invoice_extractor.domain.InvoiceData;
import com.invextract.invoice_extractor.domain.InvoiceExtraction;
import com.invextract.invoice_extractor.domain.InvoiceLineItem;
import com.invextract.invoice_extractor.domain.ReviewAudit;
import com.invextract.invoice_extractor.domain.VendorData;
import com.invextract.invoice_extractor.dto.InvoiceExtractionResponseDto;
import com.invextract.invoice_extractor.dto.ReprocessRequestDto;
import com.invextract.invoice_extractor.dto.ReviewUpdateRequestDto;
import com.invextract.invoice_extractor.exception.AiExtractionException;
import com.invextract.invoice_extractor.exception.InvalidStateTransitionException;
import com.invextract.invoice_extractor.exception.InvalidUploadException;
import com.invextract.invoice_extractor.exception.OcrException;
import com.invextract.invoice_extractor.exception.ResourceNotFoundException;
import com.invextract.invoice_extractor.port.AiExtractionPort;
import com.invextract.invoice_extractor.port.AiExtractionResult;
import com.invextract.invoice_extractor.port.ExtractedEvidence;
import com.invextract.invoice_extractor.port.ExtractedInvoice;
import com.invextract.invoice_extractor.port.ExtractedLineItem;
import com.invextract.invoice_extractor.port.OcrPort;
import com.invextract.invoice_extractor.port.OcrResult;
import com.invextract.invoice_extractor.port.StoragePort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class InvoiceExtractionService {

    private static final Logger log = LoggerFactory.getLogger(InvoiceExtractionService.class);

    private final ExtractionPersistenceService persistenceService;
    private final StoragePort storagePort;
    private final OcrPort ocrPort;
    private final AiExtractionPort aiExtractionPort;
    private final InvoiceProperties properties;
    private final ObjectMapper objectMapper;
    private final InvoiceExtractionMapper mapper;

    public InvoiceExtractionService(
            ExtractionPersistenceService persistenceService,
            StoragePort storagePort,
            OcrPort ocrPort,
            AiExtractionPort aiExtractionPort,
            InvoiceProperties properties,
            ObjectMapper objectMapper,
            InvoiceExtractionMapper mapper
    ) {
        this.persistenceService = persistenceService;
        this.storagePort = storagePort;
        this.ocrPort = ocrPort;
        this.aiExtractionPort = aiExtractionPort;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.mapper = mapper;
    }

    public InvoiceExtractionResponseDto processUpload(MultipartFile file, String correlationId) {
        log.info("[{}] Received invoice upload: filename={}, size={}", correlationId, file.getOriginalFilename(), file.getSize());

        validateUpload(file);

        byte[] fileBytes;
        try {
            fileBytes = file.getBytes();
        } catch (IOException e) {
            throw new InvalidUploadException("Failed to read uploaded file contents: " + e.getMessage());
        }

        String contentHash = computeSha256(fileBytes);
        log.info("[{}] Computed SHA-256 content hash: {}", correlationId, contentHash);

        // Check for duplicates
        Optional<InvoiceExtraction> existing = persistenceService.findNonFailedByContentHash(contentHash);
        if (existing.isPresent()) {
            InvoiceExtraction dup = existing.get();
            log.info("[{}] Duplicate upload detected. Reusing existing extraction: id={}, status={}", correlationId, dup.getId(), dup.getStatus());
            return mapper.toResponseDto(dup);
        }

        // Store image
        String imageStorageKey = storagePort.storeImage(file.getOriginalFilename(), fileBytes, file.getContentType());
        log.info("[{}] Stored image with key: {}", correlationId, imageStorageKey);

        // Create initial record
        InvoiceExtraction extraction = new InvoiceExtraction(
                UUID.randomUUID(),
                contentHash,
                file.getOriginalFilename(),
                file.getContentType(),
                file.getSize(),
                imageStorageKey,
                correlationId,
                properties.getSchemaVersion()
        );
        extraction = persistenceService.save(extraction);
        UUID extractionId = extraction.getId();

        // Pipeline execution
        try {
            // Stage 1: OCR
            persistenceService.updateStatus(extractionId, ExtractionStatus.OCR_PROCESSING);
            OcrResult ocrResult = executeWithRetry(() -> ocrPort.processImage(fileBytes, file.getContentType()), "OCR", correlationId);

            String ocrJson = objectMapper.writeValueAsString(ocrResult);
            String ocrArtifactKey = storagePort.storeArtifact("ocr_result", ocrJson, "1.0");

            extraction = persistenceService.findById(extractionId).orElseThrow();
            extraction.addArtifact(new ArtifactRecord(ArtifactType.OCR_JSON, ocrArtifactKey, "1.0", ocrResult.engineVersion(), Instant.now()));
            extraction.transitionStatus(ExtractionStatus.OCR_COMPLETE);
            persistenceService.save(extraction);
            log.info("[{}] OCR completed successfully. Stored artifact: {}", correlationId, ocrArtifactKey);

            // Stage 2: AI Extraction
            persistenceService.updateStatus(extractionId, ExtractionStatus.AI_PROCESSING);
            AiExtractionResult aiResult = executeWithRetry(() -> aiExtractionPort.extractInvoice(ocrResult, properties.getSchemaVersion()), "AI Extraction", correlationId);

            String aiResponseKey = storagePort.storeArtifact("ai_response", aiResult.rawResponseJson(), "1.0");
            String aiRequestKey = storagePort.storeArtifact("ai_request", aiResult.rawRequestJson(), "1.0");

            extraction = persistenceService.findById(extractionId).orElseThrow();
            extraction.addArtifact(new ArtifactRecord(ArtifactType.AI_REQUEST_JSON, aiRequestKey, "1.0", aiResult.modelName(), Instant.now()));
            extraction.addArtifact(new ArtifactRecord(ArtifactType.AI_RESPONSE_JSON, aiResponseKey, "1.0", aiResult.modelName(), Instant.now()));

            // Stage 3: Normalization & Validation
            populateExtractedData(extraction, aiResult, ocrResult);

            ExtractionStatus finalStatus = evaluateExtractionStatus(extraction, aiResult.overallConfidence());
            extraction.setStatus(finalStatus);

            extraction = persistenceService.save(extraction);
            log.info("[{}] Pipeline completed for extraction id={}, final status={}", correlationId, extractionId, finalStatus);

            return mapper.toResponseDto(extraction);

        } catch (OcrException e) {
            log.error("[{}] OCR failed for extraction id={}: {}", correlationId, extractionId, e.getMessage());
            extraction = persistenceService.markFailed(extractionId, FailureCategory.OCR_FAILURE, e.getMessage());
            return mapper.toResponseDto(extraction);
        } catch (AiExtractionException e) {
            log.error("[{}] AI Extraction failed for extraction id={}: {}", correlationId, extractionId, e.getMessage());
            extraction = persistenceService.markFailed(extractionId, FailureCategory.AI_FAILURE, e.getMessage());
            return mapper.toResponseDto(extraction);
        } catch (Exception e) {
            log.error("[{}] Unexpected pipeline error for extraction id={}: {}", correlationId, extractionId, e.getMessage(), e);
            extraction = persistenceService.markFailed(extractionId, FailureCategory.AI_FAILURE, "Pipeline execution error: " + e.getMessage());
            return mapper.toResponseDto(extraction);
        }
    }

    public InvoiceExtractionResponseDto getExtraction(UUID id) {
        InvoiceExtraction extraction = persistenceService.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice extraction not found: " + id));
        return mapper.toResponseDto(extraction);
    }

    public InvoiceExtractionResponseDto updateReviewedFields(UUID id, ReviewUpdateRequestDto request, String correlationId) {
        log.info("[{}] Updating reviewed fields for extraction: {}", correlationId, id);

        InvoiceExtraction extraction = persistenceService.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice extraction not found: " + id));

        InvoiceData data = extraction.getInvoiceData();
        if (data == null) {
            data = new InvoiceData();
            extraction.setInvoiceData(data);
        }

        String reviewer = request.reviewerName() != null ? request.reviewerName() : "reviewer";
        String notes = request.reviewerNotes();
        Instant now = Instant.now();

        if (request.invoiceNumber() != null && !request.invoiceNumber().equals(data.getInvoiceNumber())) {
            extraction.addReviewAudit(new ReviewAudit("invoiceNumber", data.getInvoiceNumber(), request.invoiceNumber(), notes, reviewer, now));
            data.setInvoiceNumber(request.invoiceNumber());
        }

        if (request.invoiceDate() != null && !request.invoiceDate().equals(data.getInvoiceDate())) {
            extraction.addReviewAudit(new ReviewAudit("invoiceDate", String.valueOf(data.getInvoiceDate()), String.valueOf(request.invoiceDate()), notes, reviewer, now));
            data.setInvoiceDate(request.invoiceDate());
        }

        if (request.dueDate() != null && !request.dueDate().equals(data.getDueDate())) {
            extraction.addReviewAudit(new ReviewAudit("dueDate", String.valueOf(data.getDueDate()), String.valueOf(request.dueDate()), notes, reviewer, now));
            data.setDueDate(request.dueDate());
        }

        if (request.currency() != null && !request.currency().equals(data.getCurrency())) {
            extraction.addReviewAudit(new ReviewAudit("currency", data.getCurrency(), request.currency(), notes, reviewer, now));
            data.setCurrency(request.currency());
        }

        if (request.subtotal() != null && !request.subtotal().equals(data.getSubtotal())) {
            extraction.addReviewAudit(new ReviewAudit("subtotal", String.valueOf(data.getSubtotal()), String.valueOf(request.subtotal()), notes, reviewer, now));
            data.setSubtotal(request.subtotal());
        }

        if (request.taxAmount() != null && !request.taxAmount().equals(data.getTaxAmount())) {
            extraction.addReviewAudit(new ReviewAudit("taxAmount", String.valueOf(data.getTaxAmount()), String.valueOf(request.taxAmount()), notes, reviewer, now));
            data.setTaxAmount(request.taxAmount());
        }

        if (request.totalAmount() != null && !request.totalAmount().equals(data.getTotalAmount())) {
            extraction.addReviewAudit(new ReviewAudit("totalAmount", String.valueOf(data.getTotalAmount()), String.valueOf(request.totalAmount()), notes, reviewer, now));
            data.setTotalAmount(request.totalAmount());
        }

        if (request.paymentTerms() != null && !request.paymentTerms().equals(data.getPaymentTerms())) {
            extraction.addReviewAudit(new ReviewAudit("paymentTerms", data.getPaymentTerms(), request.paymentTerms(), notes, reviewer, now));
            data.setPaymentTerms(request.paymentTerms());
        }

        if (request.vendorName() != null || request.vendorAddress() != null || request.vendorTaxId() != null) {
            VendorData vendor = data.getVendor() != null ? data.getVendor() : new VendorData();
            if (request.vendorName() != null && !request.vendorName().equals(vendor.getName())) {
                extraction.addReviewAudit(new ReviewAudit("vendor.name", vendor.getName(), request.vendorName(), notes, reviewer, now));
                vendor.setName(request.vendorName());
            }
            if (request.vendorAddress() != null && !request.vendorAddress().equals(vendor.getAddress())) {
                extraction.addReviewAudit(new ReviewAudit("vendor.address", vendor.getAddress(), request.vendorAddress(), notes, reviewer, now));
                vendor.setAddress(request.vendorAddress());
            }
            if (request.vendorTaxId() != null && !request.vendorTaxId().equals(vendor.getTaxId())) {
                extraction.addReviewAudit(new ReviewAudit("vendor.taxId", vendor.getTaxId(), request.vendorTaxId(), notes, reviewer, now));
                vendor.setTaxId(request.vendorTaxId());
            }
            data.setVendor(vendor);
        }

        if (!extraction.transitionStatus(ExtractionStatus.REVIEWED)) {
            throw new InvalidStateTransitionException("Cannot transition extraction from " + extraction.getStatus() + " to REVIEWED");
        }
        extraction = persistenceService.save(extraction);
        return mapper.toResponseDto(extraction);
    }

    public InvoiceExtractionResponseDto reprocessExtraction(UUID id, ReprocessRequestDto request, String correlationId) {
        log.info("[{}] Reprocessing extraction from stored OCR artifact: {}", correlationId, id);

        InvoiceExtraction extraction = persistenceService.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice extraction not found: " + id));

        ArtifactRecord ocrArtifact = extraction.getArtifacts().stream()
                .filter(a -> a.getArtifactType() == ArtifactType.OCR_JSON)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Cannot reprocess: no stored OCR artifact found for extraction " + id));

        String ocrJson = storagePort.getArtifact(ocrArtifact.getStorageKey());
        OcrResult ocrResult;
        try {
            ocrResult = objectMapper.readValue(ocrJson, OcrResult.class);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to parse stored OCR artifact: " + e.getMessage(), e);
        }

        try {
            persistenceService.updateStatus(id, ExtractionStatus.AI_PROCESSING);
            AiExtractionResult aiResult = executeWithRetry(() -> aiExtractionPort.extractInvoice(ocrResult, properties.getSchemaVersion()), "Reprocess AI", correlationId);

            String aiResponseKey = storagePort.storeArtifact("ai_response_reprocess", aiResult.rawResponseJson(), "1.0");
            extraction = persistenceService.findById(id).orElseThrow();
            extraction.addArtifact(new ArtifactRecord(ArtifactType.AI_RESPONSE_JSON, aiResponseKey, "1.0", aiResult.modelName(), Instant.now()));

            extraction.addReviewAudit(new ReviewAudit(
                    "reprocess",
                    "previous_run",
                    aiResult.modelName(),
                    "Reprocessed from stored OCR artifact. Model: " + aiResult.modelName(),
                    "system",
                    Instant.now()
            ));

            populateExtractedData(extraction, aiResult, ocrResult);
            ExtractionStatus status = evaluateExtractionStatus(extraction, aiResult.overallConfidence());
            extraction.setStatus(status);

            extraction = persistenceService.save(extraction);
            log.info("[{}] Reprocessing completed with status: {}", correlationId, status);
            return mapper.toResponseDto(extraction);

        } catch (Exception e) {
            log.error("[{}] Reprocessing failed: {}", correlationId, e.getMessage(), e);
            extraction = persistenceService.markFailed(id, FailureCategory.AI_FAILURE, "Reprocessing failed: " + e.getMessage());
            return mapper.toResponseDto(extraction);
        }
    }

    private void populateExtractedData(InvoiceExtraction extraction, AiExtractionResult aiResult, OcrResult ocrResult) {
        ExtractedInvoice ei = aiResult.invoice();
        if (ei == null) {
            return;
        }

        BigDecimal ocrTotal = extractExplicitTotal(ocrResult.fullText());
        if (ocrTotal != null && (ei.totalAmount() == null || ocrTotal.compareTo(ei.totalAmount()) != 0)) {
            log.warn("AI total {} disagrees with explicit OCR total {}; using OCR value", ei.totalAmount(), ocrTotal);
        }

        InvoiceData data = new InvoiceData();
        data.setInvoiceNumber(ei.invoiceNumber());
        data.setInvoiceDate(ei.invoiceDate());
        data.setDueDate(ei.dueDate());
        data.setCurrency(ei.currency());
        data.setSubtotal(normalizeSubtotal(ei, ocrTotal));
        data.setTaxAmount(ei.taxAmount());
        data.setTotalAmount(ocrTotal != null ? ocrTotal : ei.totalAmount());
        data.setPaymentTerms(ei.paymentTerms());

        if (ei.vendor() != null) {
            data.setVendor(new VendorData(
                    ei.vendor().name(),
                    ei.vendor().address(),
                    ei.vendor().taxId(),
                    ei.vendor().email(),
                    ei.vendor().phone()
            ));
        }

        if (ei.lineItems() != null) {
            for (ExtractedLineItem li : ei.lineItems()) {
                data.addLineItem(new InvoiceLineItem(
                        li.itemCode(),
                        li.description(),
                        li.quantity(),
                        li.unitPrice(),
                        li.taxAmount(),
                        li.lineTotal()
                ));
            }
        }

        extraction.setInvoiceData(data);

        // Populate field evidences
        if (aiResult.evidences() != null) {
            for (ExtractedEvidence ev : aiResult.evidences()) {
                extraction.addFieldEvidence(new FieldEvidence(
                        ev.fieldName(),
                        ev.extractedValue(),
                        ev.ocrSnippet(),
                        ev.ocrRegionId(),
                        ev.confidenceScore(),
                        ev.reviewStatus()
                ));
            }
        }

    }

    private BigDecimal extractExplicitTotal(String ocrText) {
        if (ocrText == null || ocrText.isBlank()) {
            return null;
        }

        Pattern pattern = Pattern.compile(
                "(?i)(?:total amount of this invoice|amount due)\\s*\\$?\\s*([0-9][0-9,]*\\.\\d{2})"
        );
        Matcher matcher = pattern.matcher(ocrText);
        if (!matcher.find()) {
            return null;
        }

        try {
            return new BigDecimal(matcher.group(1).replace(",", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private BigDecimal normalizeSubtotal(ExtractedInvoice invoice, BigDecimal ocrTotal) {
        BigDecimal subtotal = invoice.subtotal();
        if (ocrTotal == null || (invoice.taxAmount() != null && invoice.taxAmount().signum() != 0)
                || invoice.lineItems() == null || invoice.lineItems().isEmpty()) {
            return subtotal;
        }

        BigDecimal lineItemsTotal = invoice.lineItems().stream()
                .map(ExtractedLineItem::lineTotal)
                .filter(value -> value != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (lineItemsTotal.compareTo(ocrTotal) == 0
                && (subtotal == null || subtotal.compareTo(lineItemsTotal) != 0)) {
            log.warn("AI subtotal {} disagrees with line-item total {}; using reconciled value", subtotal, lineItemsTotal);
            return lineItemsTotal;
        }
        return subtotal;
    }

    private ExtractionStatus evaluateExtractionStatus(InvoiceExtraction extraction, double confidence) {
        InvoiceData data = extraction.getInvoiceData();
        if (data == null) {
            return ExtractionStatus.NEEDS_REVIEW;
        }

        // Flag review if confidence is low
        if (confidence < 0.80) {
            return ExtractionStatus.NEEDS_REVIEW;
        }

        // Flag review if crucial fields are missing
        if (data.getInvoiceNumber() == null || data.getTotalAmount() == null) {
            return ExtractionStatus.NEEDS_REVIEW;
        }

        // Flag review if subtotal + tax != total (within small tolerance)
        if (data.getSubtotal() != null && data.getTaxAmount() != null && data.getTotalAmount() != null) {
            BigDecimal computedTotal = data.getSubtotal().add(data.getTaxAmount());
            if (computedTotal.subtract(data.getTotalAmount()).abs().compareTo(new BigDecimal("0.05")) > 0) {
                return ExtractionStatus.NEEDS_REVIEW;
            }
        }

        return ExtractionStatus.EXTRACTED;
    }

    private void validateUpload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidUploadException("Uploaded file cannot be empty");
        }

        if (file.getSize() > properties.getUpload().getMaxSizeBytes()) {
            throw new InvalidUploadException("File size exceeds maximum allowed of " + properties.getUpload().getMaxSizeBytes() + " bytes");
        }

        String mimeType = file.getContentType();
        if (mimeType == null || !properties.getUpload().getAllowedMimeTypeList().contains(mimeType.toLowerCase())) {
            throw new InvalidUploadException("Unsupported file type: '" + mimeType + "'. Allowed types are: " + properties.getUpload().getAllowedMimeTypes());
        }
    }

    private String computeSha256(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(data);
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm not available", e);
        }
    }

    private <T> T executeWithRetry(RetryableSupplier<T> supplier, String operationName, String correlationId) throws Exception {
        int maxAttempts = properties.getRetry().getMaxAttempts();
        long backoffMillis = properties.getRetry().getBackoffMillis();

        Exception lastException = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return supplier.get();
            } catch (Exception e) {
                lastException = e;
                log.warn("[{}] Attempt {} of {} for operation '{}' failed: {}", correlationId, attempt, maxAttempts, operationName, e.getMessage());
                if (attempt < maxAttempts) {
                    try {
                        Thread.sleep(backoffMillis * attempt);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException("Retry backoff interrupted", ie);
                    }
                }
            }
        }
        throw lastException;
    }

    @FunctionalInterface
    private interface RetryableSupplier<T> {
        T get() throws Exception;
    }
}

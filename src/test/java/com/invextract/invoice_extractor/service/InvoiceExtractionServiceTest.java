package com.invextract.invoice_extractor.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.invextract.invoice_extractor.config.InvoiceProperties;
import com.invextract.invoice_extractor.domain.ArtifactRecord;
import com.invextract.invoice_extractor.domain.ArtifactType;
import com.invextract.invoice_extractor.domain.ExtractionStatus;
import com.invextract.invoice_extractor.domain.FailureCategory;
import com.invextract.invoice_extractor.domain.InvoiceData;
import com.invextract.invoice_extractor.domain.InvoiceExtraction;
import com.invextract.invoice_extractor.dto.InvoiceExtractionResponseDto;
import com.invextract.invoice_extractor.dto.ReprocessRequestDto;
import com.invextract.invoice_extractor.dto.ReviewUpdateRequestDto;
import com.invextract.invoice_extractor.exception.InvalidStateTransitionException;
import com.invextract.invoice_extractor.exception.InvalidUploadException;
import com.invextract.invoice_extractor.exception.OcrException;
import com.invextract.invoice_extractor.port.AiExtractionPort;
import com.invextract.invoice_extractor.port.AiExtractionResult;
import com.invextract.invoice_extractor.port.ExtractedEvidence;
import com.invextract.invoice_extractor.port.ExtractedInvoice;
import com.invextract.invoice_extractor.port.ExtractedLineItem;
import com.invextract.invoice_extractor.port.ExtractedVendor;
import com.invextract.invoice_extractor.port.OcrPort;
import com.invextract.invoice_extractor.port.OcrResult;
import com.invextract.invoice_extractor.port.StoragePort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InvoiceExtractionServiceTest {

    @Mock
    private ExtractionPersistenceService persistenceService;

    @Mock
    private StoragePort storagePort;

    @Mock
    private OcrPort ocrPort;

    @Mock
    private AiExtractionPort aiExtractionPort;

    private InvoiceProperties properties;
    private ObjectMapper objectMapper;
    private InvoiceExtractionMapper mapper;
    private InvoiceExtractionService service;

    @BeforeEach
    void setUp() {
        properties = new InvoiceProperties();
        properties.getRetry().setMaxAttempts(1); // fast in tests
        objectMapper = new ObjectMapper();
        mapper = new InvoiceExtractionMapper();
        service = new InvoiceExtractionService(
                persistenceService,
                storagePort,
                ocrPort,
                aiExtractionPort,
                properties,
                objectMapper,
                mapper
        );
    }

    @Test
    void processUpload_success() {
        byte[] content = "fake-image-bytes-1".getBytes();
        MockMultipartFile file = new MockMultipartFile("file", "invoice.png", "image/png", content);
        String correlationId = "corr-123";

        when(persistenceService.findNonFailedByContentHash(anyString())).thenReturn(Optional.empty());
        when(storagePort.storeImage(anyString(), any(), anyString())).thenReturn("images/invoice.png");

        InvoiceExtraction initial = new InvoiceExtraction(
                UUID.randomUUID(), "hash1", "invoice.png", "image/png", (long) content.length, "images/invoice.png", correlationId, "1.0"
        );
        when(persistenceService.save(any(InvoiceExtraction.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(persistenceService.findById(any())).thenReturn(Optional.of(initial));

        OcrResult ocrResult = new OcrResult("Invoice 101 Total: 100", Collections.emptyList(), 95.0, "tesseract");
        when(ocrPort.processImage(any(), anyString())).thenReturn(ocrResult);
        when(storagePort.storeArtifact(anyString(), anyString(), anyString())).thenReturn("artifacts/ocr.json");

        ExtractedVendor vendor = new ExtractedVendor("Acme Corp", "123 Main St", "TAX-1", "a@acme.com", "123");
        ExtractedLineItem item = new ExtractedLineItem("ITM-1", "Service", BigDecimal.ONE, new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("100.00"));
        ExtractedInvoice invoice = new ExtractedInvoice(
                "INV-101", LocalDate.now(), LocalDate.now().plusDays(30), "USD",
                new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("100.00"), "Net 30", vendor, List.of(item)
        );
        ExtractedEvidence evidence = new ExtractedEvidence("totalAmount", "100.00", "Total: 100", "b1", 0.95, "AUTOMATIC");
        AiExtractionResult aiResult = new AiExtractionResult(invoice, List.of(evidence), "{}", "{}", "gpt-4o-mini", 0.95);
        when(aiExtractionPort.extractInvoice(any(), anyString())).thenReturn(aiResult);

        InvoiceExtractionResponseDto response = service.processUpload(file, correlationId);

        assertNotNull(response);
        assertEquals(ExtractionStatus.EXTRACTED, response.status());
        assertNotNull(response.invoice());
        assertEquals("INV-101", response.invoice().invoiceNumber());
        assertEquals(new BigDecimal("100.00"), response.invoice().totalAmount());
        assertEquals("Acme Corp", response.invoice().vendor().name());
    }

    @Test
    void processUpload_prefersExplicitOcrTotalWhenAiMisformatsIt() {
        byte[] content = "pdf-content".getBytes();
        MockMultipartFile file = new MockMultipartFile("file", "invoice.pdf", "application/pdf", content);

        when(persistenceService.findNonFailedByContentHash(anyString())).thenReturn(Optional.empty());
        when(storagePort.storeImage(anyString(), any(), anyString())).thenReturn("images/invoice.pdf");

        InvoiceExtraction initial = new InvoiceExtraction(
                UUID.randomUUID(), "hash-pdf", "invoice.pdf", "application/pdf", (long) content.length,
                "images/invoice.pdf", "corr-pdf", "1.0"
        );
        when(persistenceService.save(any(InvoiceExtraction.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(persistenceService.findById(any())).thenReturn(Optional.of(initial));

        OcrResult ocrResult = new OcrResult(
                "Total amount of this invoice $ 1,673.01",
                Collections.emptyList(),
                100.0,
                "pdfbox-text"
        );
        when(ocrPort.processImage(any(), anyString())).thenReturn(ocrResult);
        when(storagePort.storeArtifact(anyString(), anyString(), anyString())).thenReturn("artifacts/result.json");

        ExtractedInvoice invoice = new ExtractedInvoice(
                "INV-1001", LocalDate.of(2025, 6, 21), null, "CAD",
                new BigDecimal("1.67301"), BigDecimal.ZERO, new BigDecimal("1.67301"),
                null, null, List.of(new ExtractedLineItem(
                        null, "Charges", null, null, null, new BigDecimal("1673.01")
                ))
        );
        AiExtractionResult aiResult = new AiExtractionResult(invoice, Collections.emptyList(), "{}", "{}", "llama3.1:8b", 0.95);
        when(aiExtractionPort.extractInvoice(any(), anyString())).thenReturn(aiResult);

        InvoiceExtractionResponseDto response = service.processUpload(file, "corr-pdf");

        assertEquals(new BigDecimal("1673.01"), response.invoice().subtotal());
        assertEquals(new BigDecimal("1673.01"), response.invoice().totalAmount());
    }

    @Test
    void processUpload_duplicateDetected_reusesExisting() {
        byte[] content = "duplicate-image".getBytes();
        MockMultipartFile file = new MockMultipartFile("file", "inv.jpg", "image/jpeg", content);

        InvoiceExtraction existing = new InvoiceExtraction(
                UUID.randomUUID(), "hash", "inv.jpg", "image/jpeg", (long) content.length, "images/inv.jpg", "corr-prev", "1.0"
        );
        existing.setStatus(ExtractionStatus.EXTRACTED);
        InvoiceData idata = new InvoiceData();
        idata.setInvoiceNumber("INV-EXISTING");
        existing.setInvoiceData(idata);

        when(persistenceService.findNonFailedByContentHash(anyString())).thenReturn(Optional.of(existing));

        InvoiceExtractionResponseDto response = service.processUpload(file, "corr-new");

        assertNotNull(response);
        assertEquals("INV-EXISTING", response.invoice().invoiceNumber());
        verify(storagePort, never()).storeImage(anyString(), any(), anyString());
        verify(ocrPort, never()).processImage(any(), anyString());
    }

    @Test
    void processUpload_ocrFailure_haltsPipelineAndMarksFailed() {
        byte[] content = "unreadable-image".getBytes();
        MockMultipartFile file = new MockMultipartFile("file", "bad.png", "image/png", content);
        String correlationId = "corr-fail";

        when(persistenceService.findNonFailedByContentHash(anyString())).thenReturn(Optional.empty());
        when(storagePort.storeImage(anyString(), any(), anyString())).thenReturn("images/bad.png");

        InvoiceExtraction initial = new InvoiceExtraction(
                UUID.randomUUID(), "hash", "bad.png", "image/png", (long) content.length, "images/bad.png", correlationId, "1.0"
        );
        when(persistenceService.save(any(InvoiceExtraction.class))).thenAnswer(invocation -> invocation.getArgument(0));

        when(ocrPort.processImage(any(), anyString())).thenThrow(new OcrException("Corrupt image data"));

        InvoiceExtraction failedEntity = new InvoiceExtraction();
        failedEntity.setStatus(ExtractionStatus.FAILED);
        failedEntity.setFailureCategory(FailureCategory.OCR_FAILURE);
        failedEntity.setErrorMessage("Corrupt image data");
        when(persistenceService.markFailed(any(), eq(FailureCategory.OCR_FAILURE), anyString())).thenReturn(failedEntity);

        InvoiceExtractionResponseDto response = service.processUpload(file, correlationId);

        assertNotNull(response);
        assertEquals(ExtractionStatus.FAILED, response.status());
        assertEquals(FailureCategory.OCR_FAILURE, response.failureCategory());
        verify(aiExtractionPort, never()).extractInvoice(any(), anyString());
    }

    @Test
    void processUpload_totalsMismatch_setsNeedsReview() {
        byte[] content = "mismatch-image".getBytes();
        MockMultipartFile file = new MockMultipartFile("file", "mismatch.jpg", "image/jpeg", content);

        when(persistenceService.findNonFailedByContentHash(anyString())).thenReturn(Optional.empty());
        when(storagePort.storeImage(anyString(), any(), anyString())).thenReturn("images/mismatch.jpg");

        InvoiceExtraction initial = new InvoiceExtraction(
                UUID.randomUUID(), "hash", "mismatch.jpg", "image/jpeg", (long) content.length, "images/mismatch.jpg", "corr", "1.0"
        );
        when(persistenceService.save(any(InvoiceExtraction.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(persistenceService.findById(any())).thenReturn(Optional.of(initial));

        OcrResult ocrResult = new OcrResult("text", Collections.emptyList(), 95.0, "tesseract");
        when(ocrPort.processImage(any(), anyString())).thenReturn(ocrResult);

        // Subtotal 100 + Tax 10 != Total 200 (discrepancy)
        ExtractedInvoice invoice = new ExtractedInvoice(
                "INV-DISCREPANCY", LocalDate.now(), LocalDate.now().plusDays(30), "USD",
                new BigDecimal("100.00"), new BigDecimal("10.00"), new BigDecimal("200.00"), "Net 30", null, Collections.emptyList()
        );
        AiExtractionResult aiResult = new AiExtractionResult(invoice, Collections.emptyList(), "{}", "{}", "model", 0.95);
        when(aiExtractionPort.extractInvoice(any(), anyString())).thenReturn(aiResult);

        InvoiceExtractionResponseDto response = service.processUpload(file, "corr");

        assertEquals(ExtractionStatus.NEEDS_REVIEW, response.status());
    }

    @Test
    void processUpload_invalidMimeType_throwsInvalidUploadException() {
        MockMultipartFile file = new MockMultipartFile("file", "test.txt", "text/plain", "plain-text".getBytes());

        assertThrows(InvalidUploadException.class, () -> service.processUpload(file, "corr"));
    }

    @Test
    void updateReviewedFields_success_auditsChangesAndMarksReviewed() {
        UUID id = UUID.randomUUID();
        InvoiceExtraction extraction = new InvoiceExtraction(id, "h", "inv.png", "image/png", 100L, "key", "c", "1.0");
        extraction.setStatus(ExtractionStatus.NEEDS_REVIEW);
        InvoiceData data = new InvoiceData();
        data.setInvoiceNumber("OLD-101");
        data.setTotalAmount(new BigDecimal("100.00"));
        extraction.setInvoiceData(data);

        when(persistenceService.findById(id)).thenReturn(Optional.of(extraction));
        when(persistenceService.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ReviewUpdateRequestDto request = new ReviewUpdateRequestDto(
                "NEW-101", null, null, null, null, null, new BigDecimal("120.00"), null, null, null, null,
                "Corrected values from review", "Jane Doe"
        );

        InvoiceExtractionResponseDto response = service.updateReviewedFields(id, request, "corr");

        assertEquals(ExtractionStatus.REVIEWED, response.status());
        assertEquals("NEW-101", response.invoice().invoiceNumber());
        assertEquals(new BigDecimal("120.00"), response.invoice().totalAmount());
        assertEquals(2, response.reviewAudits().size());
    }

    @Test
    void updateReviewedFields_invalidTransition_throwsInvalidStateTransitionException() {
        UUID id = UUID.randomUUID();
        InvoiceExtraction extraction = new InvoiceExtraction(id, "h", "inv.png", "image/png", 100L, "key", "c", "1.0");
        extraction.setStatus(ExtractionStatus.UPLOADED);

        when(persistenceService.findById(id)).thenReturn(Optional.of(extraction));

        ReviewUpdateRequestDto request = new ReviewUpdateRequestDto(
                "NEW-101", null, null, null, null, null, null, null, null, null, null,
                "notes", "Jane"
        );

        assertThrows(InvalidStateTransitionException.class, () -> service.updateReviewedFields(id, request, "corr"));
    }

    @Test
    void reprocessExtraction_success_loadsOcrAndExtractsAgain() {
        UUID id = UUID.randomUUID();
        InvoiceExtraction extraction = new InvoiceExtraction(id, "h", "inv.png", "image/png", 100L, "key", "c", "1.0");
        extraction.setStatus(ExtractionStatus.NEEDS_REVIEW);
        extraction.addArtifact(new ArtifactRecord(ArtifactType.OCR_JSON, "artifacts/ocr.json", "1.0", "tess", Instant.now()));

        when(persistenceService.findById(id)).thenReturn(Optional.of(extraction));
        when(storagePort.getArtifact("artifacts/ocr.json")).thenReturn("{\"fullText\":\"Reprocessed Text\",\"blocks\":[],\"overallConfidence\":95.0,\"engineVersion\":\"tesseract\"}");

        ExtractedInvoice invoice = new ExtractedInvoice(
                "INV-REPROCESSED", LocalDate.now(), null, "USD",
                new BigDecimal("50.00"), BigDecimal.ZERO, new BigDecimal("50.00"), null, null, Collections.emptyList()
        );
        AiExtractionResult aiResult = new AiExtractionResult(invoice, Collections.emptyList(), "{}", "{}", "gpt-4o", 0.95);
        when(aiExtractionPort.extractInvoice(any(), anyString())).thenReturn(aiResult);
        when(persistenceService.save(any())).thenAnswer(inv -> inv.getArgument(0));

        InvoiceExtractionResponseDto response = service.reprocessExtraction(id, new ReprocessRequestDto("gpt-4o", null), "corr");

        assertEquals(ExtractionStatus.EXTRACTED, response.status());
        assertEquals("INV-REPROCESSED", response.invoice().invoiceNumber());
        verify(storagePort).getArtifact("artifacts/ocr.json");
    }
}

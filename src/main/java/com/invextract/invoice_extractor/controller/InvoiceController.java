package com.invextract.invoice_extractor.controller;

import com.invextract.invoice_extractor.config.CorrelationIdFilter;
import com.invextract.invoice_extractor.dto.InvoiceExtractionResponseDto;
import com.invextract.invoice_extractor.dto.ReprocessRequestDto;
import com.invextract.invoice_extractor.dto.ReviewUpdateRequestDto;
import com.invextract.invoice_extractor.service.InvoiceExtractionService;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RestController
@RequestMapping("/api/invoices")
public class InvoiceController {

    private final InvoiceExtractionService extractionService;

    public InvoiceController(InvoiceExtractionService extractionService) {
        this.extractionService = extractionService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<InvoiceExtractionResponseDto> uploadInvoice(
            @RequestParam("file") MultipartFile file
    ) {
        String correlationId = resolveCorrelationId();
        InvoiceExtractionResponseDto response = extractionService.processUpload(file, correlationId);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<InvoiceExtractionResponseDto> getInvoice(@PathVariable("id") UUID id) {
        InvoiceExtractionResponseDto response = extractionService.getExtraction(id);
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{id}")
    public ResponseEntity<InvoiceExtractionResponseDto> updateReview(
            @PathVariable("id") UUID id,
            @RequestBody ReviewUpdateRequestDto request
    ) {
        String correlationId = resolveCorrelationId();
        InvoiceExtractionResponseDto response = extractionService.updateReviewedFields(id, request, correlationId);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/reprocess")
    public ResponseEntity<InvoiceExtractionResponseDto> reprocessInvoice(
            @PathVariable("id") UUID id,
            @RequestBody(required = false) ReprocessRequestDto request
    ) {
        String correlationId = resolveCorrelationId();
        ReprocessRequestDto effectiveRequest = request != null ? request : new ReprocessRequestDto(null, null);
        InvoiceExtractionResponseDto response = extractionService.reprocessExtraction(id, effectiveRequest, correlationId);
        return ResponseEntity.ok(response);
    }

    private String resolveCorrelationId() {
        String id = MDC.get(CorrelationIdFilter.MDC_KEY);
        return id != null ? id : UUID.randomUUID().toString();
    }
}

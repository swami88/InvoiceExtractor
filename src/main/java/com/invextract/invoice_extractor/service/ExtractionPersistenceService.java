package com.invextract.invoice_extractor.service;

import com.invextract.invoice_extractor.domain.ExtractionStatus;
import com.invextract.invoice_extractor.domain.FailureCategory;
import com.invextract.invoice_extractor.domain.InvoiceExtraction;
import com.invextract.invoice_extractor.repository.InvoiceExtractionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
public class ExtractionPersistenceService {

    private final InvoiceExtractionRepository repository;

    public ExtractionPersistenceService(InvoiceExtractionRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public InvoiceExtraction save(InvoiceExtraction extraction) {
        return repository.save(extraction);
    }

    @Transactional(readOnly = true)
    public Optional<InvoiceExtraction> findById(UUID id) {
        return repository.findById(id);
    }

    @Transactional(readOnly = true)
    public Optional<InvoiceExtraction> findNonFailedByContentHash(String contentHash) {
        return repository.findFirstByContentHashAndStatusNotOrderByCreatedAtDesc(contentHash, ExtractionStatus.FAILED);
    }

    @Transactional
    public InvoiceExtraction updateStatus(UUID id, ExtractionStatus newStatus) {
        InvoiceExtraction extraction = repository.findById(id).orElseThrow();
        extraction.transitionStatus(newStatus);
        return repository.save(extraction);
    }

    @Transactional
    public InvoiceExtraction markFailed(UUID id, FailureCategory category, String errorMessage) {
        InvoiceExtraction extraction = repository.findById(id).orElseThrow();
        extraction.fail(category, errorMessage);
        return repository.save(extraction);
    }
}

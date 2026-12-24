package com.invextract.invoice_extractor.repository;

import com.invextract.invoice_extractor.domain.ExtractionStatus;
import com.invextract.invoice_extractor.domain.InvoiceExtraction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface InvoiceExtractionRepository extends JpaRepository<InvoiceExtraction, UUID> {

    Optional<InvoiceExtraction> findFirstByContentHashAndStatusNotOrderByCreatedAtDesc(String contentHash, ExtractionStatus status);

    Optional<InvoiceExtraction> findFirstByContentHashOrderByCreatedAtDesc(String contentHash);

    List<InvoiceExtraction> findByStatus(ExtractionStatus status);
}

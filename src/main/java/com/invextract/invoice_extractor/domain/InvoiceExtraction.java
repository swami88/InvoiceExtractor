package com.invextract.invoice_extractor.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "invoice_extractions")
public class InvoiceExtraction {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(nullable = false, length = 64)
    private String contentHash;

    private String originalFileName;

    private String mimeType;

    private Long fileSizeBytes;

    private String imageStorageKey;

    @Column(length = 1000000)
    private String extractedText;

    private String ocrEngine;

    private String aiModel;

    private Double overallConfidence;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ExtractionStatus status;

    @Enumerated(EnumType.STRING)
    private FailureCategory failureCategory;

    @Column(length = 2000)
    private String errorMessage;

    @Column(nullable = false)
    private String schemaVersion;

    private String correlationId;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @OneToOne(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JoinColumn(name = "invoice_data_id")
    private InvoiceData invoiceData;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JoinColumn(name = "extraction_id")
    private List<FieldEvidence> fieldEvidences = new ArrayList<>();

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JoinColumn(name = "extraction_id")
    private List<ArtifactRecord> artifacts = new ArrayList<>();

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JoinColumn(name = "extraction_id")
    private List<ReviewAudit> reviewAudits = new ArrayList<>();

    public InvoiceExtraction() {
        this.id = UUID.randomUUID();
        this.status = ExtractionStatus.UPLOADED;
        this.schemaVersion = "1.0";
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public InvoiceExtraction(UUID id, String contentHash, String originalFileName, String mimeType, Long fileSizeBytes, String imageStorageKey, String correlationId, String schemaVersion) {
        this.id = id != null ? id : UUID.randomUUID();
        this.contentHash = contentHash;
        this.originalFileName = originalFileName;
        this.mimeType = mimeType;
        this.fileSizeBytes = fileSizeBytes;
        this.imageStorageKey = imageStorageKey;
        this.correlationId = correlationId;
        this.schemaVersion = schemaVersion != null ? schemaVersion : "1.0";
        this.status = ExtractionStatus.UPLOADED;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    @PrePersist
    public void onPrePersist() {
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
        this.updatedAt = Instant.now();
    }

    @PreUpdate
    public void onPreUpdate() {
        this.updatedAt = Instant.now();
    }

    public boolean transitionStatus(ExtractionStatus newStatus) {
        if (this.status != null && !this.status.canTransitionTo(newStatus)) {
            return false;
        }
        this.status = newStatus;
        return true;
    }

    public void fail(FailureCategory category, String message) {
        this.status = ExtractionStatus.FAILED;
        this.failureCategory = category;
        this.errorMessage = message;
    }

    // Getters and Setters

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getContentHash() {
        return contentHash;
    }

    public void setContentHash(String contentHash) {
        this.contentHash = contentHash;
    }

    public String getOriginalFileName() {
        return originalFileName;
    }

    public void setOriginalFileName(String originalFileName) {
        this.originalFileName = originalFileName;
    }

    public String getMimeType() {
        return mimeType;
    }

    public void setMimeType(String mimeType) {
        this.mimeType = mimeType;
    }

    public Long getFileSizeBytes() {
        return fileSizeBytes;
    }

    public void setFileSizeBytes(Long fileSizeBytes) {
        this.fileSizeBytes = fileSizeBytes;
    }

    public String getImageStorageKey() {
        return imageStorageKey;
    }

    public void setImageStorageKey(String imageStorageKey) {
        this.imageStorageKey = imageStorageKey;
    }

    public String getExtractedText() {
        return extractedText;
    }

    public void setExtractedText(String extractedText) {
        this.extractedText = extractedText;
    }

    public String getOcrEngine() {
        return ocrEngine;
    }

    public void setOcrEngine(String ocrEngine) {
        this.ocrEngine = ocrEngine;
    }

    public String getAiModel() {
        return aiModel;
    }

    public void setAiModel(String aiModel) {
        this.aiModel = aiModel;
    }

    public Double getOverallConfidence() {
        return overallConfidence;
    }

    public void setOverallConfidence(Double overallConfidence) {
        this.overallConfidence = overallConfidence;
    }

    public ExtractionStatus getStatus() {
        return status;
    }

    public void setStatus(ExtractionStatus status) {
        this.status = status;
    }

    public FailureCategory getFailureCategory() {
        return failureCategory;
    }

    public void setFailureCategory(FailureCategory failureCategory) {
        this.failureCategory = failureCategory;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public String getSchemaVersion() {
        return schemaVersion;
    }

    public void setSchemaVersion(String schemaVersion) {
        this.schemaVersion = schemaVersion;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public void setCorrelationId(String correlationId) {
        this.correlationId = correlationId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public InvoiceData getInvoiceData() {
        return invoiceData;
    }

    public void setInvoiceData(InvoiceData invoiceData) {
        this.invoiceData = invoiceData;
    }

    public List<FieldEvidence> getFieldEvidences() {
        return fieldEvidences;
    }

    public void setFieldEvidences(List<FieldEvidence> fieldEvidences) {
        this.fieldEvidences = fieldEvidences;
    }

    public void addFieldEvidence(FieldEvidence evidence) {
        if (evidence != null) {
            this.fieldEvidences.add(evidence);
        }
    }

    public List<ArtifactRecord> getArtifacts() {
        return artifacts;
    }

    public void setArtifacts(List<ArtifactRecord> artifacts) {
        this.artifacts = artifacts;
    }

    public void addArtifact(ArtifactRecord artifact) {
        if (artifact != null) {
            this.artifacts.add(artifact);
        }
    }

    public List<ReviewAudit> getReviewAudits() {
        return reviewAudits;
    }

    public void setReviewAudits(List<ReviewAudit> reviewAudits) {
        this.reviewAudits = reviewAudits;
    }

    public void addReviewAudit(ReviewAudit audit) {
        if (audit != null) {
            this.reviewAudits.add(audit);
        }
    }
}

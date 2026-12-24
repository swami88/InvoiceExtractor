package com.invextract.invoice_extractor.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "field_evidences")
public class FieldEvidence {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String fieldName;

    @Column(length = 2000)
    private String extractedValue;

    @Column(length = 2000)
    private String ocrSnippet;

    private String ocrRegionId;

    private Double confidenceScore;

    private String reviewStatus;

    public FieldEvidence() {
    }

    public FieldEvidence(String fieldName, String extractedValue, String ocrSnippet, String ocrRegionId, Double confidenceScore, String reviewStatus) {
        this.fieldName = fieldName;
        this.extractedValue = extractedValue;
        this.ocrSnippet = ocrSnippet;
        this.ocrRegionId = ocrRegionId;
        this.confidenceScore = confidenceScore;
        this.reviewStatus = reviewStatus;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getFieldName() {
        return fieldName;
    }

    public void setFieldName(String fieldName) {
        this.fieldName = fieldName;
    }

    public String getExtractedValue() {
        return extractedValue;
    }

    public void setExtractedValue(String extractedValue) {
        this.extractedValue = extractedValue;
    }

    public String getOcrSnippet() {
        return ocrSnippet;
    }

    public void setOcrSnippet(String ocrSnippet) {
        this.ocrSnippet = ocrSnippet;
    }

    public String getOcrRegionId() {
        return ocrRegionId;
    }

    public void setOcrRegionId(String ocrRegionId) {
        this.ocrRegionId = ocrRegionId;
    }

    public Double getConfidenceScore() {
        return confidenceScore;
    }

    public void setConfidenceScore(Double confidenceScore) {
        this.confidenceScore = confidenceScore;
    }

    public String getReviewStatus() {
        return reviewStatus;
    }

    public void setReviewStatus(String reviewStatus) {
        this.reviewStatus = reviewStatus;
    }
}

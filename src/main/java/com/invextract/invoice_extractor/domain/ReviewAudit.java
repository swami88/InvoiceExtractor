package com.invextract.invoice_extractor.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "review_audits")
public class ReviewAudit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String changedField;

    @Column(length = 2000)
    private String previousValue;

    @Column(length = 2000)
    private String newValue;

    @Column(length = 1000)
    private String notes;

    private String modifiedBy;

    private Instant modifiedAt;

    public ReviewAudit() {
    }

    public ReviewAudit(String changedField, String previousValue, String newValue, String notes, String modifiedBy, Instant modifiedAt) {
        this.changedField = changedField;
        this.previousValue = previousValue;
        this.newValue = newValue;
        this.notes = notes;
        this.modifiedBy = modifiedBy;
        this.modifiedAt = modifiedAt != null ? modifiedAt : Instant.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getChangedField() {
        return changedField;
    }

    public void setChangedField(String changedField) {
        this.changedField = changedField;
    }

    public String getPreviousValue() {
        return previousValue;
    }

    public void setPreviousValue(String previousValue) {
        this.previousValue = previousValue;
    }

    public String getNewValue() {
        return newValue;
    }

    public void setNewValue(String newValue) {
        this.newValue = newValue;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public String getModifiedBy() {
        return modifiedBy;
    }

    public void setModifiedBy(String modifiedBy) {
        this.modifiedBy = modifiedBy;
    }

    public Instant getModifiedAt() {
        return modifiedAt;
    }

    public void setModifiedAt(Instant modifiedAt) {
        this.modifiedAt = modifiedAt;
    }
}

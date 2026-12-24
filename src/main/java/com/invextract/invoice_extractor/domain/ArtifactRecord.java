package com.invextract.invoice_extractor.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "artifact_records")
public class ArtifactRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ArtifactType artifactType;

    @Column(nullable = false)
    private String storageKey;

    private String version;

    private String modelOrEngine;

    private Instant createdAt;

    public ArtifactRecord() {
    }

    public ArtifactRecord(ArtifactType artifactType, String storageKey, String version, String modelOrEngine, Instant createdAt) {
        this.artifactType = artifactType;
        this.storageKey = storageKey;
        this.version = version;
        this.modelOrEngine = modelOrEngine;
        this.createdAt = createdAt != null ? createdAt : Instant.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public ArtifactType getArtifactType() {
        return artifactType;
    }

    public void setArtifactType(ArtifactType artifactType) {
        this.artifactType = artifactType;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public void setStorageKey(String storageKey) {
        this.storageKey = storageKey;
    }

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    public String getModelOrEngine() {
        return modelOrEngine;
    }

    public void setModelOrEngine(String modelOrEngine) {
        this.modelOrEngine = modelOrEngine;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}

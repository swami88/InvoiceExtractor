package com.invextract.invoice_extractor.port;

public interface StoragePort {

    String storeImage(String originalFilename, byte[] content, String mimeType);

    byte[] getImage(String storageKey);

    String storeArtifact(String name, String content, String version);

    String getArtifact(String storageKey);
}

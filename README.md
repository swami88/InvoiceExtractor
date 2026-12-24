# Invoice Extractor

An API-only Spring Boot service that accepts invoice images or PDFs, extracts structured invoice data, stores the result, and supports review and reprocessing.

## Features

- JPEG, PNG, and PDF invoice upload
- PDF text extraction with PDFBox and OCR through Tesseract
- AI extraction using Ollama's OpenAI-compatible API
- H2 persistence for local development
- Local storage for uploaded images and JSON artifacts
- Extraction retrieval, review updates, and reprocessing
- Correlation IDs and structured error responses

## Requirements

- Java 25
- Maven Wrapper (`mvnw.cmd` is included)
- Tesseract OCR installed and available on `PATH` for image or scanned-PDF OCR
- Ollama running locally with the `llama3.1:8b` model
- Apache PDFBox is included as a Maven dependency

## Configuration

The default configuration is in `src/main/resources/application.properties`.

The AI adapter sends extracted document text to Ollama using its OpenAI-compatible API. The default configuration is:

```properties
invoice.ai.base-url=http://localhost:11434/v1
invoice.ai.api-key=ollama
invoice.ai.model=llama3.1:8b
```

Ollama does not require the placeholder API key for local access, but this application requires a non-empty value other than `dummy-key` to call the AI API. Install Ollama, start it if it is not already running, and pull the model:

```powershell
ollama serve
```

In another terminal:

```powershell
ollama pull llama3.1:8b
ollama list
```

Other defaults include an in-memory H2 database, `.\data` for uploaded files and artifacts, and `tesseract` as the OCR executable. PDFBox extracts embedded PDF text; scanned PDFs require Tesseract. A PDF containing both embedded text and scanned pages may not have its scanned pages processed.

**Important:** The configured image OCR mock fallback can return fabricated sample data if Tesseract fails. The AI adapter also falls back to heuristic extraction if the API call fails. Review extracted values rather than treating a successful status as proof of accuracy.

Provider, upload, storage, OCR, and retry settings can be overridden with Spring configuration properties.

## Run locally

```powershell
.\mvnw.cmd spring-boot:run
```

The application starts on `http://localhost:8080`.

## API

### Upload an invoice

```powershell
curl.exe -X POST http://localhost:8080/api/invoices `
  -F "file=@C:\path\to\invoice.png"
```

For the included sample PDF:

```powershell
curl.exe -X POST http://localhost:8080/api/invoices `
  -F "file=@data\sample-pdf-invoice.pdf"
```

One observed response is shown below. IDs, timestamps, artifact paths, and AI-generated values vary between runs.

```json
{
  "id": "74bb032b-540a-49f9-b636-b59821a4cbf6",
  "contentHash": "4dd6fbbe11077589923147e407076b661ec2a97b814db46e74ed92d89d7a0dc0",
  "originalFileName": "sample-pdf-invoice.pdf",
  "mimeType": "application/pdf",
  "fileSizeBytes": 1175949,
  "status": "EXTRACTED",
  "failureCategory": null,
  "errorMessage": null,
  "schemaVersion": "1.0",
  "correlationId": "4a2e00bd-69eb-4c79-a542-82d8cb32a658",
  "createdAt": "2026-12-24T06:48:35.672002Z",
  "updatedAt": "2026-12-24T06:50:31.091096800Z",
  "invoice": {
    "invoiceNumber": "90000001620",
    "invoiceDate": "2025-06-21",
    "dueDate": "2025-07-06",
    "currency": "CAD",
    "subtotal": 1673.01,
    "taxAmount": null,
    "totalAmount": 1673.01,
    "paymentTerms": "15 days from date of invoice. Late payment fees at 18% per annum will be charged on any invoice paid after due date.",
    "vendor": {
      "name": "Canada Post Corporation",
      "address": "2701 RIVERSIDE DR, OTTAWA ON K1A 1L7",
      "taxId": "HST/GST 119321495; QST 1006393299",
      "email": "cmg@canadapost.ca",
      "phone": "1-866-607-6301"
    },
    "lineItems": [
      {"id": 1, "itemCode": null, "description": "Parcels", "quantity": null, "unitPrice": null, "taxAmount": 97.98, "lineTotal": 97.98},
      {"id": 2, "itemCode": null, "description": "Commercial/Smartmail Marketing", "quantity": null, "unitPrice": null, "taxAmount": 216.9, "lineTotal": 216.9},
      {"id": 3, "itemCode": null, "description": "Specialized services", "quantity": null, "unitPrice": null, "taxAmount": 1240.0, "lineTotal": 1240.0},
      {"id": 4, "itemCode": null, "description": "Shipments", "quantity": null, "unitPrice": null, "taxAmount": 168.13, "lineTotal": 168.13},
      {"id": 5, "itemCode": null, "description": "Adjustments", "quantity": null, "unitPrice": null, "taxAmount": -50.0, "lineTotal": -50.0}
    ]
  },
  "fieldEvidences": [
    {"id": 1, "fieldName": "Customer number", "extractedValue": "1234567", "ocrSnippet": "Customer number1234567", "ocrRegionId": null, "confidenceScore": 1.0, "reviewStatus": "AUTOMATIC"},
    {"id": 2, "fieldName": "Invoice number", "extractedValue": "90000001620", "ocrSnippet": "Invoice number90000001620", "ocrRegionId": null, "confidenceScore": 1.0, "reviewStatus": "AUTOMATIC"},
    {"id": 3, "fieldName": "Invoice date", "extractedValue": "2025-06-21", "ocrSnippet": "Invoice date (Y-M-D)2025-06-21", "ocrRegionId": null, "confidenceScore": 1.0, "reviewStatus": "AUTOMATIC"},
    {"id": 4, "fieldName": "Due date", "extractedValue": "2025-07-06", "ocrSnippet": "Due date (Y-M-D) 2025-07-06", "ocrRegionId": null, "confidenceScore": 1.0, "reviewStatus": "AUTOMATIC"},
    {"id": 5, "fieldName": "Total amount", "extractedValue": "$ 1,673.01", "ocrSnippet": "Total amount of this invoice $ 1,673.01", "ocrRegionId": null, "confidenceScore": 1.0, "reviewStatus": "AUTOMATIC"}
  ],
  "artifacts": [
    {"id": 1, "artifactType": "OCR_JSON", "storageKey": "artifacts/ocr_result_832716a3-7a99-4eb4-832c-b5b0c487e4c6.json", "version": "1.0", "modelOrEngine": "pdfbox-text", "createdAt": "2026-12-24T06:48:36.316109Z"},
    {"id": 2, "artifactType": "AI_REQUEST_JSON", "storageKey": "artifacts/ai_request_afdf0afc-ad4a-46b9-8f64-a804db64e28b.json", "version": "1.0", "modelOrEngine": "llama3.1:8b", "createdAt": "2026-12-24T06:50:31.072096900Z"},
    {"id": 3, "artifactType": "AI_RESPONSE_JSON", "storageKey": "artifacts/ai_response_6ee42593-d6aa-451b-8cc0-a1f3dbc82748.json", "version": "1.0", "modelOrEngine": "llama3.1:8b", "createdAt": "2026-12-24T06:50:31.072096900Z"}
  ],
  "reviewAudits": []
}
```

**Review required:** This observed response has the correct total, but its line-item `taxAmount` values appear to duplicate the line totals. The artifact paths and extraction ID are examples from that run, not persistent references.

### Retrieve an extraction

```powershell
curl.exe http://localhost:8080/api/invoices/{id}
```

### Update reviewed fields

```powershell
curl.exe -X PATCH http://localhost:8080/api/invoices/{id} `
  -H "Content-Type: application/json" `
  -d "{}"
```

### Reprocess an extraction

```powershell
curl.exe -X POST http://localhost:8080/api/invoices/{id}/reprocess
```

## Test

```powershell
.\mvnw.cmd test
```

Run the full verification build with:

```powershell
.\mvnw.cmd clean verify
```

## Project structure

- `controller` - HTTP API endpoints and error handling
- `service` - extraction orchestration and mapping
- `domain` - persisted invoice and review model
- `port` - OCR, AI, and storage abstractions
- `adapter` - PDFBox, Tesseract, OpenAI-compatible, and local storage implementations
- `repository` - persistence access

## Architecture

The application uses ports and adapters to separate extraction orchestration from external services:

```text
HTTP client -> InvoiceController -> InvoiceExtractionService
                                      |-> OcrPort -> DocumentOcrAdapter -> PDFBox / Tesseract
                                      |-> AiExtractionPort -> OpenAiCompatibleExtractionAdapter -> Ollama
                                      |-> StoragePort -> LocalStorageAdapter -> filesystem
                                      `-> ExtractionPersistenceService -> JPA repository -> H2
```

The controller is the inbound HTTP adapter. The application service coordinates extraction through outbound OCR, AI, and storage ports. `DocumentOcrAdapter` uses an `OcrStrategy` per supported MIME type: PDFBox for PDFs and Tesseract for JPEG/PNG. This makes those adapters replaceable without changing the orchestration.

The architecture is not fully hexagonal: the controller depends directly on the concrete service, the service uses Spring's `MultipartFile`, and persistence uses Spring Data JPA directly rather than an application-defined persistence port.

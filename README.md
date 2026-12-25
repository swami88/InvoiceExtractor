# Invoice Extractor

An API-only Spring Boot service that accepts an invoice image or PDF, extracts its text, sends that text to an AI model, and stores the structured result.

## Features

- JPEG, PNG, and PDF invoice upload
- PDF text extraction with PDFBox and OCR through Tesseract
- AI extraction using Ollama's OpenAI-compatible API
- H2 persistence for local development
- Local storage for uploaded images
- Extraction retrieval
- Correlation IDs and structured error responses

## Requirements

- Java 25
- Maven Wrapper (`mvnw.cmd` is included)
- Tesseract OCR installed and available on `PATH` for image or scanned-PDF OCR
- Ollama running locally with the `llama3.1:8b` model
- Apache PDFBox is included as a Maven dependency

## Configuration

The default configuration is in `src/main/resources/application.properties`.

The AI adapter sends only the extracted document text to Ollama using its OpenAI-compatible API. The default configuration is:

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

Other defaults include an in-memory H2 database, `.\data` for uploaded files, and `tesseract` as the OCR executable. PDFBox extracts embedded PDF text; scanned PDFs require Tesseract.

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

The response contains the extracted text and the custom invoice JSON:

```json
{
  "id": "generated-id",
  "originalFileName": "sample-pdf-invoice.pdf",
  "mimeType": "application/pdf",
  "extractedText": "Invoice number ... Total amount ...",
  "ocrEngine": "pdfbox-text",
  "aiModel": "llama3.1:8b",
  "overallConfidence": 0.95,
  "status": "EXTRACTED",
  "invoice": {
    "invoiceNumber": "90000001620",
    "invoiceDate": "2025-06-21",
    "totalAmount": 1673.01
  }
}
```

### Retrieve an extraction

```powershell
curl.exe http://localhost:8080/api/invoices/{id}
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

- `controller` - upload/retrieval endpoints and error handling
- `service` - extraction orchestration and mapping
- `domain` - persisted invoice model
- `port` - OCR, AI, and storage abstractions
- `adapter` - PDFBox, Tesseract, OpenAI-compatible, and local storage implementations
- `repository` - persistence access

## Architecture

The application uses a single synchronous pipeline:

```text
HTTP client -> InvoiceController -> InvoiceExtractionService
                                      |-> OcrPort -> PDFBox / Tesseract -> extractedText
                                      |-> AiExtractionPort -> OpenAiCompatibleExtractionAdapter -> Ollama
                                      |-> ExtractionPersistenceService -> JPA repository -> H2
```

The upload response contains the OCR text (`extractedText`) alongside the custom invoice JSON under `invoice`. PDFBox handles text-based PDFs; Tesseract handles images and scanned PDF pages.

# Invoice Extractor

An API-only Spring Boot service that accepts invoice images, extracts structured invoice data, stores the result, and supports review and reprocessing.

## Features

- JPEG, PNG, and PDF invoice upload
- OCR through Tesseract
- OpenAI-compatible AI extraction
- H2 persistence for local development
- Local storage for uploaded images and JSON artifacts
- Extraction retrieval, review updates, and reprocessing
- Correlation IDs and structured error responses

## Requirements

- Java 25
- Maven Wrapper (`mvnw.cmd` is included)
- Tesseract OCR installed and available on `PATH` for real OCR
- An OpenAI-compatible API key for AI extraction
- Apache PDFBox is included for rendering PDF pages before OCR

## Configuration

The default configuration is in `src/main/resources/application.properties`.

Set the AI API key before starting the application:

```powershell
$env:OPENAI_API_KEY = "your-api-key"
```

By default, the service uses:

- H2 in-memory database
- `./data` for images and JSON artifacts
- `tesseract` as the OCR executable
- `gpt-4o-mini` through `https://api.openai.com/v1`
- A mock OCR fallback when Tesseract is unavailable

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
- `adapter` - Tesseract, OpenAI-compatible, and local storage implementations
- `repository` - persistence access

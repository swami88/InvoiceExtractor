# Invoice Extraction Implementation Design

## Goal

Build an API-only Spring Boot service that accepts an invoice image, extracts structured invoice data, stores the result, and supports later review and reprocessing.

The first milestone is a synchronous MVP. Authentication, a web UI, production database selection, and containerization are deferred.

## Processing pipeline

1. Accept a `multipart/form-data` upload through `POST /api/invoices` using a `file` field.
2. Validate the MIME type and size. Initially accept JPEG and PNG only.
3. Generate a safe storage name and store the original image through an image-storage abstraction. The MVP implementation uses the local filesystem.
4. Create a durable extraction record with an internal ID, content hash, schema version, and initial status.
5. Run OCR through an `OcrService` abstraction. The first adapter uses Tesseract.
6. Persist structured OCR output, including text, layout regions, coordinates, and confidence values.
7. Send OCR output and relevant layout/confidence metadata to an `InvoiceExtractor` abstraction. The first provider adapter targets a configurable OpenAI-compatible vision-capable model.
8. Persist the raw AI response and model/prompt metadata as versioned JSON artifacts.
9. Validate and normalize the AI result into relational invoice data.
10. Persist field confidence, review metadata, and links to OCR evidence.
11. Return the extraction resource with its ID, status, normalized result, and review metadata.

OCR failures stop the pipeline before the AI stage. Retryable external failures use bounded retries with backoff; invalid uploads and validation failures are not automatically retried.

## Architecture

Keep the pipeline stages behind application interfaces so external providers and storage implementations can change independently:

- **API layer**: multipart upload, retrieval, review updates, and reprocessing endpoints.
- **Application layer**: orchestration of upload, OCR, extraction, validation, persistence, retry, and status transitions.
- **OCR port**: accepts an image reference and returns structured OCR output.
- **AI extraction port**: accepts OCR data and returns a versioned structured extraction plus provider metadata.
- **Storage port**: stores and retrieves original images and raw JSON artifacts.
- **Persistence layer**: stores normalized invoice data, line items, extraction metadata, statuses, and audit information.

External OCR, AI, and file operations must remain outside database transactions. Individual database state transitions should be transactional.

## Data model

Use H2 for local development and tests. Keep the persistence model portable for a later production database.

The normalized model should include:

- **Extraction**: internal ID, content hash, image reference, status, schema version, timestamps, correlation ID, failure category, and review metadata.
- **Invoice**: invoice number, invoice/date fields, due date, currency, subtotal, tax, total, payment terms, and vendor reference.
- **Vendor**: extracted vendor identity and address/contact fields.
- **Line item**: separate records linked to the invoice, including description, quantity, unit price, tax, and line total.
- **Field evidence**: field name/value references to OCR text or region identifiers, confidence, and review state.
- **Artifacts**: references to versioned raw OCR and AI JSON payloads, prompt/model metadata, and timestamps.
- **Review audit**: changed field, previous value, new value, actor information when available, and change timestamp.

Use decimal-safe numeric values for money. Currency is nullable when absent or ambiguous; never silently infer a currency. Keep the internal extraction ID separate from the supplier's invoice number.

## Statuses

Use an explicit state machine rather than arbitrary status strings. The initial states are:

`UPLOADED → OCR_COMPLETE → EXTRACTED → NEEDS_REVIEW → REVIEWED`

Define separate failure states/categories for invalid upload, OCR failure, AI failure, validation failure, storage failure, and timeout. Only valid transitions may be requested through the API.

## API contract

### Create extraction

`POST /api/invoices`

- Request: `multipart/form-data` with a `file` field.
- Response: `201 Created` with the extraction ID, status, normalized invoice result when available, field confidence/review metadata, and correlation ID.

### Retrieve extraction

`GET /api/invoices/{id}`

Returns the stored extraction, normalized invoice data, status, review metadata, and failure information safe for API clients.

### Update reviewed fields

`PATCH /api/invoices/{id}`

Accepts targeted normalized-field corrections. Apply the same schema validation as AI results and record audit metadata for each change.

### Reprocess extraction

`POST /api/invoices/{id}/reprocess`

Reprocesses from stored OCR data without requiring another image upload. Allow the request to identify a prompt/model version when supported, and record the reprocessing event.

### Errors

Use one structured error shape for expected failures:

- correlation ID
- machine-readable error code
- human-readable message
- field or request details where applicable

Do not expose stack traces, provider credentials, or raw internal provider errors.

## Configuration

Environment-backed configuration should provide:

- Tesseract executable path
- upload size limit and accepted MIME types
- local image and artifact storage locations
- AI provider endpoint, model, credentials, and timeout
- retry count and backoff
- processing timeout
- retention periods
- extraction schema, prompt, and model versions

Do not commit credentials or deployment-specific values.

## Testing strategy

- Unit-test validation, schema mapping, status transitions, retry classification, duplicate detection, and error mapping.
- Mock OCR, AI, and file-storage ports so tests do not make network calls or depend on machine-local files.
- Use H2-backed integration tests for persistence and API behavior.
- Cover successful extraction, incomplete/low-confidence extraction, invalid upload, OCR failure, AI failure, duplicate upload, timeout, review updates, and reprocessing.
- Keep the context smoke test independent of a production datasource until database configuration is introduced.

## Implementation sequence

1. Add H2 and test configuration; define the extraction status and domain model.
2. Add upload validation and local image/artifact storage.
3. Implement the OCR port and Tesseract adapter.
4. Implement structured OCR persistence and evidence mapping.
5. Implement the AI extraction port and configurable provider adapter.
6. Add normalization, validation, field confidence, and review status handling.
7. Add create/retrieve/review/reprocess endpoints and structured errors.
8. Add duplicate detection, retries, timeouts, retention configuration, correlation IDs, and structured logging.
9. Add focused unit and H2-backed integration coverage for the complete pipeline.

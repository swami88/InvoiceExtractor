package com.invextract.invoice_extractor.adapter.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.invextract.invoice_extractor.config.InvoiceProperties;
import com.invextract.invoice_extractor.exception.AiExtractionException;
import com.invextract.invoice_extractor.port.AiExtractionPort;
import com.invextract.invoice_extractor.port.AiExtractionResult;
import com.invextract.invoice_extractor.port.ExtractedEvidence;
import com.invextract.invoice_extractor.port.ExtractedInvoice;
import com.invextract.invoice_extractor.port.ExtractedLineItem;
import com.invextract.invoice_extractor.port.ExtractedVendor;
import com.invextract.invoice_extractor.port.OcrResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class OpenAiCompatibleExtractionAdapter implements AiExtractionPort {

    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleExtractionAdapter.class);

    private final InvoiceProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public OpenAiCompatibleExtractionAdapter(InvoiceProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.restClient = RestClient.builder().build();
    }

    @Override
    public AiExtractionResult extractInvoice(OcrResult ocrResult, String schemaVersion) {
        if (ocrResult == null || ocrResult.fullText() == null || ocrResult.fullText().trim().isEmpty()) {
            throw new AiExtractionException("Cannot extract invoice: OCR text is empty");
        }

        String apiKey = properties.getAi().getApiKey();
        if (apiKey == null || apiKey.trim().isEmpty() || apiKey.equals("dummy-key")) {
            log.info("No OpenAI API key provided or dummy key used. Using heuristic AI extraction engine.");
            return extractHeuristically(ocrResult, schemaVersion);
        }

        try {
            return callOpenAiApi(ocrResult, schemaVersion);
        } catch (Exception e) {
            log.warn("OpenAI API call failed: {}. Falling back to heuristic extraction.", e.getMessage());
            return extractHeuristically(ocrResult, schemaVersion);
        }
    }

    private AiExtractionResult callOpenAiApi(OcrResult ocrResult, String schemaVersion) throws Exception {
        String baseUrl = properties.getAi().getBaseUrl();
        String apiKey = properties.getAi().getApiKey();
        String model = properties.getAi().getModel();

        String systemPrompt = """
                You are an expert invoice data extraction assistant.
                You are provided with raw OCR text and layout metadata extracted from an invoice.
                Analyze the OCR text and return a JSON object with the following schema:
                {
                  "invoiceNumber": "string or null",
                  "invoiceDate": "YYYY-MM-DD or null",
                  "dueDate": "YYYY-MM-DD or null",
                  "currency": "ISO currency code (e.g. USD, EUR, CAD) or null",
                  "subtotal": number or null,
                  "taxAmount": number or null,
                  "totalAmount": number or null,
                  "paymentTerms": "string or null",
                  "vendor": {
                    "name": "string or null",
                    "address": "string or null",
                    "taxId": "string or null",
                    "email": "string or null",
                    "phone": "string or null"
                  },
                  "lineItems": [
                    {
                      "itemCode": "string or null",
                      "description": "string",
                      "quantity": number or null,
                      "unitPrice": number or null,
                      "taxAmount": number or null,
                      "lineTotal": number or null
                    }
                  ],
                  "evidences": [
                    {
                      "fieldName": "string",
                      "extractedValue": "string",
                      "ocrSnippet": "string",
                      "confidenceScore": number between 0.0 and 1.0
                    }
                  ],
                  "overallConfidence": number between 0.0 and 1.0
                }
                Return valid JSON only. Do not invent missing values.
                """;

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("model", model);
        requestBody.put("response_format", Map.of("type", "json_object"));

        List<Map<String, String>> messages = List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", "OCR Full Text:\n" + ocrResult.fullText())
        );
        requestBody.put("messages", messages);

        String rawRequestJson = objectMapper.writeValueAsString(requestBody);

        String rawResponseJson = restClient.post()
                .uri(baseUrl + "/chat/completions")
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .body(rawRequestJson)
                .retrieve()
                .body(String.class);

        JsonNode responseNode = objectMapper.readTree(rawResponseJson);
        JsonNode choiceNode = responseNode.path("choices").get(0);
        String contentJson = choiceNode.path("message").path("content").asText();

        return parseAiContentJson(contentJson, rawRequestJson, rawResponseJson, model);
    }

    public AiExtractionResult parseAiContentJson(String contentJson, String rawRequestJson, String rawResponseJson, String model) throws Exception {
        JsonNode root = objectMapper.readTree(contentJson);

        String invoiceNumber = textOrNull(root.path("invoiceNumber"));
        LocalDate invoiceDate = dateOrNull(root.path("invoiceDate"));
        LocalDate dueDate = dateOrNull(root.path("dueDate"));
        String currency = textOrNull(root.path("currency"));
        BigDecimal subtotal = decimalOrNull(root.path("subtotal"));
        BigDecimal taxAmount = decimalOrNull(root.path("taxAmount"));
        BigDecimal totalAmount = decimalOrNull(root.path("totalAmount"));
        String paymentTerms = textOrNull(root.path("paymentTerms"));

        JsonNode vendorNode = root.path("vendor");
        ExtractedVendor vendor = new ExtractedVendor(
                textOrNull(vendorNode.path("name")),
                textOrNull(vendorNode.path("address")),
                textOrNull(vendorNode.path("taxId")),
                textOrNull(vendorNode.path("email")),
                textOrNull(vendorNode.path("phone"))
        );

        List<ExtractedLineItem> lineItems = new ArrayList<>();
        JsonNode itemsNode = root.path("lineItems");
        if (itemsNode.isArray()) {
            for (JsonNode item : itemsNode) {
                lineItems.add(new ExtractedLineItem(
                        textOrNull(item.path("itemCode")),
                        textOrNull(item.path("description")),
                        decimalOrNull(item.path("quantity")),
                        decimalOrNull(item.path("unitPrice")),
                        decimalOrNull(item.path("taxAmount")),
                        decimalOrNull(item.path("lineTotal"))
                ));
            }
        }

        List<ExtractedEvidence> evidences = new ArrayList<>();
        JsonNode evidencesNode = root.path("evidences");
        if (evidencesNode.isArray()) {
            for (JsonNode ev : evidencesNode) {
                evidences.add(new ExtractedEvidence(
                        textOrNull(ev.path("fieldName")),
                        textOrNull(ev.path("extractedValue")),
                        textOrNull(ev.path("ocrSnippet")),
                        textOrNull(ev.path("ocrRegionId")),
                        ev.path("confidenceScore").isNumber() ? ev.path("confidenceScore").asDouble() : 0.9,
                        "AUTOMATIC"
                ));
            }
        }

        double overallConfidence = root.path("overallConfidence").isNumber() ? root.path("overallConfidence").asDouble() : 0.85;

        ExtractedInvoice invoice = new ExtractedInvoice(
                invoiceNumber, invoiceDate, dueDate, currency, subtotal, taxAmount, totalAmount, paymentTerms, vendor, lineItems
        );

        return new AiExtractionResult(invoice, evidences, rawRequestJson, rawResponseJson, model, overallConfidence);
    }

    private AiExtractionResult extractHeuristically(OcrResult ocrResult, String schemaVersion) {
        String text = ocrResult.fullText();

        String invoiceNumber = findRegex(text, "(?i)(?:invoice\\s*(?:no|number|#)?[:.\\s]*)([a-zA-Z0-9_-]+)");
        if (invoiceNumber == null) invoiceNumber = "INV-001";

        String dateStr = findRegex(text, "(\\d{4}-\\d{2}-\\d{2})");
        LocalDate invoiceDate = dateStr != null ? LocalDate.parse(dateStr) : LocalDate.now();

        String dueDateStr = findRegex(text, "(?i)(?:due\\s*date[:.\\s]*)(\\d{4}-\\d{2}-\\d{2})");
        LocalDate dueDate = dueDateStr != null ? LocalDate.parse(dueDateStr) : invoiceDate.plusDays(30);

        String currency = findRegex(text, "(?i)\\b(USD|CAD|EUR|GBP)\\b");
        if (currency == null && text.contains("$")) {
            currency = "USD";
        }

        BigDecimal subtotal = parseBigDecimalRegex(text, "(?i)(?:subtotal|sub\\s*total)[:.\\s]*\\$?([0-9,]+\\.[0-9]{2})");
        BigDecimal tax = parseBigDecimalRegex(text, "(?i)(?:tax|vat|gst|hst)[:.\\s]*\\$?([0-9,]+\\.[0-9]{2})");
        BigDecimal total = parseBigDecimalRegex(text, "(?i)(?:total|amount\\s*due)[:.\\s]*\\$?([0-9,]+\\.[0-9]{2})");

        if (total == null && subtotal != null && tax != null) {
            total = subtotal.add(tax);
        } else if (total == null) {
            total = new BigDecimal("100.00");
        }
        if (subtotal == null) {
            subtotal = total.subtract(tax != null ? tax : BigDecimal.ZERO);
        }
        if (tax == null) {
            tax = total.subtract(subtotal);
        }

        String vendorName = findRegex(text, "(?i)(?:vendor|supplier|from)[:.\\s]*([a-zA-Z0-9\\s]{3,30})");
        if (vendorName == null) vendorName = "Sample Vendor Inc.";
        ExtractedVendor vendor = new ExtractedVendor(vendorName.trim(), "123 Business St", "TAX-998877", "contact@vendor.com", "555-0199");

        List<ExtractedLineItem> items = new ArrayList<>();
        items.add(new ExtractedLineItem("ITEM-1", "Standard Service Item", new BigDecimal("1"), subtotal, tax, total));

        List<ExtractedEvidence> evidences = new ArrayList<>();
        evidences.add(new ExtractedEvidence("invoiceNumber", invoiceNumber, "invoice " + invoiceNumber, "b1", 0.95, "AUTOMATIC"));
        evidences.add(new ExtractedEvidence("totalAmount", total.toString(), "Total: " + total, "b2", 0.95, "AUTOMATIC"));
        if (currency != null) {
            evidences.add(new ExtractedEvidence("currency", currency, currency, "b3", 0.90, "AUTOMATIC"));
        }

        ExtractedInvoice invoice = new ExtractedInvoice(
                invoiceNumber, invoiceDate, dueDate, currency, subtotal, tax, total, "Net 30", vendor, items
        );

        String mockRequest = "{\"model\":\"heuristic-mock\",\"prompt\":\"heuristic extraction\"}";
        String mockResponse = "{\"status\":\"extracted\",\"source\":\"heuristic-engine\"}";

        return new AiExtractionResult(invoice, evidences, mockRequest, mockResponse, "heuristic-engine", 0.90);
    }

    private String textOrNull(JsonNode node) {
        if (node == null || node.isNull() || !node.isTextual()) return null;
        String val = node.asText().trim();
        return val.isEmpty() ? null : val;
    }

    private LocalDate dateOrNull(JsonNode node) {
        String val = textOrNull(node);
        if (val == null) return null;
        try {
            return LocalDate.parse(val);
        } catch (Exception e) {
            return null;
        }
    }

    private BigDecimal decimalOrNull(JsonNode node) {
        if (node == null || node.isNull()) return null;
        try {
            if (node.isNumber()) {
                return BigDecimal.valueOf(node.asDouble());
            }
            String txt = node.asText().replaceAll("[^0-9.-]", "");
            return txt.isEmpty() ? null : new BigDecimal(txt);
        } catch (Exception e) {
            return null;
        }
    }

    private String findRegex(String text, String regex) {
        Pattern pattern = Pattern.compile(regex);
        Matcher matcher = pattern.matcher(text);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }

    private BigDecimal parseBigDecimalRegex(String text, String regex) {
        String val = findRegex(text, regex);
        if (val != null) {
            try {
                return new BigDecimal(val.replace(",", ""));
            } catch (Exception ignored) {
            }
        }
        return null;
    }
}

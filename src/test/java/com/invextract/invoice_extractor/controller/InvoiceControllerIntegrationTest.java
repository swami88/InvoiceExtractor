package com.invextract.invoice_extractor.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class InvoiceControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullLifecycleTest() throws Exception {
        byte[] fakeImage = "INVOICE INV-9999\nVendor: Global Tech\nTotal: 250.00 USD\nSubtotal: 200.00\nTax: 50.00".getBytes();
        MockMultipartFile file = new MockMultipartFile("file", "test-invoice.png", "image/png", fakeImage);

        // 1. Upload Invoice -> 201 Created
        String responseContent = mockMvc.perform(multipart("/api/invoices")
                        .file(file)
                        .header("X-Correlation-ID", "corr-test-123"))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Correlation-ID", "corr-test-123"))
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.status").isNotEmpty())
                .andExpect(jsonPath("$.invoice").exists())
                .andReturn().getResponse().getContentAsString();

        JsonNode root = objectMapper.readTree(responseContent);
        String extractionId = root.get("id").asText();

        // 2. Retrieve Invoice -> 200 OK
        mockMvc.perform(get("/api/invoices/" + extractionId)
                        .header("X-Correlation-ID", "corr-test-123"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(extractionId));

        // 3. Update Review Fields -> 200 OK
        String patchJson = """
                {
                  "invoiceNumber": "INV-CORRECTED-9999",
                  "totalAmount": 260.00,
                  "reviewerNotes": "Adjusted total for tip",
                  "reviewerName": "Alice"
                }
                """;

        mockMvc.perform(patch("/api/invoices/" + extractionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(patchJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVIEWED"))
                .andExpect(jsonPath("$.invoice.invoiceNumber").value("INV-CORRECTED-9999"))
                .andExpect(jsonPath("$.invoice.totalAmount").value(260.00))
                .andExpect(jsonPath("$.reviewAudits").isArray());

        // 4. Reprocess Invoice -> 200 OK
        mockMvc.perform(post("/api/invoices/" + extractionId + "/reprocess")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(extractionId));
    }

    @Test
    void uploadInvalidMimeType_returns400() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "doc.pdf", "application/pdf", "dummy pdf content".getBytes());

        mockMvc.perform(multipart("/api/invoices")
                        .file(file))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_UPLOAD"))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void getNonExistentInvoice_returns404() throws Exception {
        mockMvc.perform(get("/api/invoices/00000000-0000-0000-0000-000000000000"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_NOT_FOUND"));
    }
}

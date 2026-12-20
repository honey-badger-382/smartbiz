package com.smartbiz.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbiz.repository.BusinessRepository;
import com.smartbiz.repository.InventoryAdjustmentRepository;
import com.smartbiz.repository.InventoryRepository;
import com.smartbiz.repository.PredictionRepository;
import com.smartbiz.repository.ProductRepository;
import com.smartbiz.repository.SaleRepository;
import com.smartbiz.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StationeryLowStockAlertTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PredictionRepository predictionRepository;

    @Autowired
    private SaleRepository saleRepository;

    @Autowired
    private InventoryAdjustmentRepository adjustmentRepository;

    @Autowired
    private InventoryRepository inventoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private BusinessRepository businessRepository;

    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    void cleanDatabase() {
        predictionRepository.deleteAll();
        saleRepository.deleteAll();
        adjustmentRepository.deleteAll();
        inventoryRepository.deleteAll();
        productRepository.deleteAll();
        businessRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void stationeryLowStockAlertsCompareStrictlyBelowMinimumAllowUpdatingMinimumAndIsolateBusinesses()
            throws Exception {
        String ownerOneToken = registerOwnerAndGetToken("Amina Khan", "amina@smartbiz.com", "secret123");
        String ownerTwoToken = registerOwnerAndGetToken("Bilal Ahmed", "bilal@smartbiz.com", "secret123");

        long stationeryId = createBusinessAndGetId(ownerOneToken, "PaperHub Stationery", "STATIONERY");
        long bakeryId = createBusinessAndGetId(ownerOneToken, "Golden Crust Bakery", "BAKERY");

        long penId = createStationeryProduct(ownerOneToken, stationeryId, "Blue Gel Pen", 10, "PEN-BLUE");
        long notebookId = createStationeryProduct(ownerOneToken, stationeryId, "A4 Notebook", 5, "NB-A4");
        long zeroMinProductId = createStationeryProduct(ownerOneToken, stationeryId, "Paper Clip Box", 0, "CLIP-01");
        long breadId = createBakeryProduct(ownerOneToken, bakeryId, "Sourdough Loaf", 2);

        // Zero min stock + zero quantity should NOT trigger a false alert
        mockMvc.perform(get("/api/businesses/" + stationeryId + "/inventory/low-stock")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Set notebook minimum stock equal to current stock (5 == 5) -> NOT below minimum
        mockMvc.perform(patch("/api/businesses/" + stationeryId + "/inventory/" + notebookId + "/min-stock")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"minStockQuantity\": 5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lowStock").value(false))
                .andExpect(jsonPath("$.shortfall").value(0));

        // Update pen minimum stock to 12 while stock is 10 -> triggers alert with shortfall 2
        mockMvc.perform(patch("/api/businesses/" + stationeryId + "/inventory/" + penId + "/min-stock")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"minStockQuantity\": 12}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lowStock").value(true))
                .andExpect(jsonPath("$.shortfall").value(2));

        // Set Bakery bread min stock to 10 (Bakery is isolated from Stationery alerts)
        mockMvc.perform(patch("/api/businesses/" + bakeryId + "/inventory/" + breadId + "/min-stock")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"minStockQuantity\": 10}"))
                .andExpect(status().isOk());

        // Stationery low-stock endpoint shows ONLY Stationery's Blue Gel Pen
        mockMvc.perform(get("/api/businesses/" + stationeryId + "/inventory/low-stock")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].productId").value(penId))
                .andExpect(jsonPath("$[0].shortfall").value(2));

        // Sell 1 A4 Notebook -> stock drops 5 -> 4 (< min 5) -> both Pen and Notebook appear
        mockMvc.perform(post("/api/businesses/" + stationeryId + "/sales")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":" + notebookId + ",\"quantity\":1}]}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/businesses/" + stationeryId + "/inventory/low-stock")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        // Deactivate Paper Clip Box (zeroMinProductId) even with high min -> deactivated products excluded
        mockMvc.perform(patch("/api/businesses/" + stationeryId + "/inventory/" + zeroMinProductId + "/min-stock")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"minStockQuantity\": 5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lowStock").value(true));

        mockMvc.perform(patch("/api/businesses/" + stationeryId + "/products/" + zeroMinProductId + "/deactivate")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/businesses/" + stationeryId + "/inventory/low-stock")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        // Owner lowers Pen minStockQuantity to 8 (below current 10) -> Pen alert clears
        mockMvc.perform(patch("/api/businesses/" + stationeryId + "/inventory/" + penId + "/min-stock")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"minStockQuantity\": 8}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lowStock").value(false));

        mockMvc.perform(get("/api/businesses/" + stationeryId + "/inventory/low-stock")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].productId").value(notebookId));

        // Negative minimum stock rejected (400 Bad Request)
        mockMvc.perform(patch("/api/businesses/" + stationeryId + "/inventory/" + penId + "/min-stock")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"minStockQuantity\": -1}"))
                .andExpect(status().isBadRequest());

        // Cross-owner access blocked (403 Forbidden)
        mockMvc.perform(get("/api/businesses/" + stationeryId + "/inventory/low-stock")
                        .header("Authorization", "Bearer " + ownerTwoToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/businesses/" + stationeryId + "/inventory/" + penId + "/min-stock")
                        .header("Authorization", "Bearer " + ownerTwoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"minStockQuantity\": 3}"))
                .andExpect(status().isForbidden());
    }

    private String registerOwnerAndGetToken(String fullName, String email, String password) throws Exception {
        String body = objectMapper.writeValueAsString(new RegisterPayload(fullName, email, password));
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    private long createBusinessAndGetId(String token, String name, String type) throws Exception {
        String body = objectMapper.writeValueAsString(new BusinessPayload(name, type));
        MvcResult res = mockMvc.perform(post("/api/businesses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }

    private long createStationeryProduct(String token, long businessId, String name, int stock, String sku)
            throws Exception {
        MvcResult res = mockMvc.perform(post("/api/businesses/" + businessId + "/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "category": "Office Supplies",
                                  "sellingPrice": 3.00,
                                  "costPrice": 1.00,
                                  "unit": "piece",
                                  "sku": "%s",
                                  "stockQuantity": %d
                                }
                                """.formatted(name, sku, stock)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }

    private long createBakeryProduct(String token, long businessId, String name, int stock) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/businesses/" + businessId + "/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "category": "Breads",
                                  "sellingPrice": 5.00,
                                  "costPrice": 2.00,
                                  "unit": "loaf",
                                  "stockQuantity": %d
                                }
                                """.formatted(name, stock)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }

    private record RegisterPayload(String fullName, String email, String password) {
    }

    private record BusinessPayload(String name, String businessType) {
    }
}

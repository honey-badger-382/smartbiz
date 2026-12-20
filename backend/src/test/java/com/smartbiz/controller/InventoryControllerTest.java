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
class InventoryControllerTest {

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
    void unauthenticatedInventoryRequestsReturn401() throws Exception {
        mockMvc.perform(get("/api/businesses/1/inventory"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void inventoryWorkflowSupportsMinStockAdjustmentsSalesDeductionLowStockAndBusinessIsolation()
            throws Exception {
        String ownerOneToken = registerOwnerAndGetToken("Amina Khan", "amina@smartbiz.com", "secret123");
        String ownerTwoToken = registerOwnerAndGetToken("Bilal Ahmed", "bilal@smartbiz.com", "secret123");

        long bakeryId = createBusinessAndGetId(ownerOneToken, "Golden Crust", "BAKERY");
        long stationeryId = createBusinessAndGetId(ownerOneToken, "PaperHub", "STATIONERY");

        long breadId = createProduct(ownerOneToken, bakeryId, "Sourdough Loaf", "Breads", "5.00", 10);
        long penId = createProduct(ownerOneToken, stationeryId, "Gel Pen", "Pens", "2.00", 12);

        // Set minimum stock threshold to 5 on Bread
        mockMvc.perform(patch("/api/businesses/" + bakeryId + "/inventory/" + breadId + "/min-stock")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"minStockQuantity\": 5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(10))
                .andExpect(jsonPath("$.minStockQuantity").value(5))
                .andExpect(jsonPath("$.lowStock").value(false));

        // Manual stock adjustment with reason (+4 restock -> 14)
        mockMvc.perform(post("/api/businesses/" + bakeryId + "/inventory/" + breadId + "/adjust")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantityChange\": 4, \"reason\": \"Afternoon bake batch\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(14))
                .andExpect(jsonPath("$.lowStock").value(false));

        // Sell 10 loaves -> stock drops to 4, which is <= minStockQuantity (5) => lowStock = true!
        mockMvc.perform(post("/api/businesses/" + bakeryId + "/sales")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":" + breadId + ",\"quantity\":10}]}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/businesses/" + bakeryId + "/inventory/low-stock")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].productId").value(breadId))
                .andExpect(jsonPath("$[0].quantity").value(4))
                .andExpect(jsonPath("$[0].lowStock").value(true));

        // Summary reflects accurate counts
        mockMvc.perform(get("/api/businesses/" + bakeryId + "/inventory/summary")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProducts").value(1))
                .andExpect(jsonPath("$.totalUnitsInStock").value(4))
                .andExpect(jsonPath("$.lowStockCount").value(1))
                .andExpect(jsonPath("$.outOfStockCount").value(0));

        // Stationery inventory is completely separate from Bakery
        mockMvc.perform(get("/api/businesses/" + stationeryId + "/inventory")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].productId").value(penId))
                .andExpect(jsonPath("$[0].quantity").value(12));

        // Adjustment history shows logged reason
        mockMvc.perform(get("/api/businesses/" + bakeryId + "/inventory/adjustments")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].adjustmentChange").value(4))
                .andExpect(jsonPath("$[0].reason").value("Afternoon bake batch"));

        // Validation: reject negative stock result, zero adjustment, blank reason
        mockMvc.perform(post("/api/businesses/" + bakeryId + "/inventory/" + breadId + "/adjust")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantityChange\": -10, \"reason\": \"Too big reduction\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/businesses/" + bakeryId + "/inventory/" + breadId + "/adjust")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantityChange\": 0, \"reason\": \"No change\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/businesses/" + bakeryId + "/inventory/" + breadId + "/adjust")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantityChange\": 2, \"reason\": \"\"}"))
                .andExpect(status().isBadRequest());

        // Cross-owner isolation (403 Forbidden)
        mockMvc.perform(get("/api/businesses/" + bakeryId + "/inventory")
                        .header("Authorization", "Bearer " + ownerTwoToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/businesses/" + bakeryId + "/inventory/" + breadId + "/adjust")
                        .header("Authorization", "Bearer " + ownerTwoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantityChange\": 5, \"reason\": \"Unauthorized\"}"))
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

    private long createProduct(
            String token, long businessId, String name, String category, String price, int stock
    ) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/businesses/" + businessId + "/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "category": "%s",
                                  "sellingPrice": %s,
                                  "costPrice": 1.00,
                                  "unit": "piece",
                                  "stockQuantity": %d
                                }
                                """.formatted(name, category, price, stock)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }

    private record RegisterPayload(String fullName, String email, String password) {
    }

    private record BusinessPayload(String name, String businessType) {
    }
}

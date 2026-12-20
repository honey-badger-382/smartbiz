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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SaleControllerTest {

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
    void unauthenticatedSalesRequestsReturn401() throws Exception {
        mockMvc.perform(get("/api/businesses/1/sales"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/businesses/1/sales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":1,\"quantity\":1}]}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void salesWorkForBakeryAndStationeryDeductStockPreserveHistoricalPriceAndRollbackOnInsufficientStock()
            throws Exception {
        String ownerOneToken = registerOwnerAndGetToken("Amina Khan", "amina@smartbiz.com", "secret123");
        String ownerTwoToken = registerOwnerAndGetToken("Bilal Ahmed", "bilal@smartbiz.com", "secret123");

        long bakeryId = createBusinessAndGetId(ownerOneToken, "Golden Crust", "BAKERY");
        long stationeryId = createBusinessAndGetId(ownerOneToken, "PaperHub", "STATIONERY");

        long breadId = createBakeryProduct(ownerOneToken, bakeryId, "Sourdough Loaf", "5.00", 10);
        long pastryId = createBakeryProduct(ownerOneToken, bakeryId, "Butter Croissant", "2.50", 2);
        long notebookId = createStationeryProduct(ownerOneToken, stationeryId, "A4 Notebook", "4.25", 8, "NB-100");

        // 1. Bakery multi-item sale succeeds and deducts inventory
        MvcResult bakerySaleResult = mockMvc.perform(post("/api/businesses/" + bakeryId + "/sales")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerName": "Walk-in Customer",
                                  "paymentMethod": "CARD",
                                  "notes": "Morning order",
                                  "items": [
                                    { "productId": %d, "quantity": 3 },
                                    { "productId": %d, "quantity": 1 }
                                  ]
                                }
                                """.formatted(breadId, pastryId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.businessId").value(bakeryId))
                .andExpect(jsonPath("$.businessType").value("BAKERY"))
                .andExpect(jsonPath("$.paymentMethod").value("CARD"))
                .andExpect(jsonPath("$.totalAmount").value(17.50))
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[0].unitPrice").value(5.00))
                .andExpect(jsonPath("$.items[0].lineTotal").value(15.00))
                .andExpect(jsonPath("$.items[1].unitPrice").value(2.50))
                .andExpect(jsonPath("$.items[1].lineTotal").value(2.50))
                .andReturn();

        long bakerySaleId = objectMapper.readTree(bakerySaleResult.getResponse().getContentAsString()).get("id").asLong();

        // Confirm stock deducted: bread 10 -> 7, pastry 2 -> 1
        mockMvc.perform(get("/api/businesses/" + bakeryId + "/products/" + breadId)
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(7));

        mockMvc.perform(get("/api/businesses/" + bakeryId + "/products/" + pastryId)
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(1));

        // 2. Same sales API works for Stationery
        mockMvc.perform(post("/api/businesses/" + stationeryId + "/sales")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerName": "Apex Academy",
                                  "paymentMethod": "UPI",
                                  "items": [
                                    { "productId": %d, "quantity": 2 }
                                  ]
                                }
                                """.formatted(notebookId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.businessType").value("STATIONERY"))
                .andExpect(jsonPath("$.totalAmount").value(8.50))
                .andExpect(jsonPath("$.items[0].unitPrice").value(4.25));

        mockMvc.perform(get("/api/businesses/" + stationeryId + "/products/" + notebookId)
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(6));

        // 3. Transactional rollback check: bread has 7 (request 2 -> valid), pastry has 1 (request 5 -> exceeds stock!)
        mockMvc.perform(post("/api/businesses/" + bakeryId + "/sales")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "paymentMethod": "CASH",
                                  "items": [
                                    { "productId": %d, "quantity": 2 },
                                    { "productId": %d, "quantity": 5 }
                                  ]
                                }
                                """.formatted(breadId, pastryId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        // Bread stock MUST still be 7 (transaction rolled back!) and bakery still has only 1 sale
        mockMvc.perform(get("/api/businesses/" + bakeryId + "/products/" + breadId)
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(7));

        mockMvc.perform(get("/api/businesses/" + bakeryId + "/sales")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        // 4. Price snapshot check: raise Sourdough price from 5.00 to 9.00, historical sale remains 5.00 / 17.50
        mockMvc.perform(put("/api/businesses/" + bakeryId + "/products/" + breadId)
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Sourdough Loaf",
                                  "category": "Breads",
                                  "sellingPrice": 9.00,
                                  "costPrice": 2.00,
                                  "unit": "loaf",
                                  "shelfLifeDays": 3,
                                  "perishable": true,
                                  "batchSize": 10
                                }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/businesses/" + bakeryId + "/sales/" + bakerySaleId)
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value(17.50))
                .andExpect(jsonPath("$.items[0].unitPrice").value(5.00))
                .andExpect(jsonPath("$.items[0].lineTotal").value(15.00));

        // 5. Deactivated product cannot be sold
        mockMvc.perform(patch("/api/businesses/" + bakeryId + "/products/" + pastryId + "/deactivate")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/businesses/" + bakeryId + "/sales")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":" + pastryId + ",\"quantity\":1}]}"))
                .andExpect(status().isBadRequest());

        // 6. Cross-owner isolation (403 Forbidden)
        mockMvc.perform(get("/api/businesses/" + bakeryId + "/sales")
                        .header("Authorization", "Bearer " + ownerTwoToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/businesses/" + bakeryId + "/sales")
                        .header("Authorization", "Bearer " + ownerTwoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":" + breadId + ",\"quantity\":1}]}"))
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

    private long createBakeryProduct(String token, long businessId, String name, String price, int stock)
            throws Exception {
        MvcResult res = mockMvc.perform(post("/api/businesses/" + businessId + "/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "category": "Breads",
                                  "sellingPrice": %s,
                                  "costPrice": 1.00,
                                  "unit": "piece",
                                  "shelfLifeDays": 3,
                                  "perishable": true,
                                  "stockQuantity": %d
                                }
                                """.formatted(name, price, stock)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }

    private long createStationeryProduct(
            String token, long businessId, String name, String price, int stock, String sku
    ) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/businesses/" + businessId + "/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "category": "Notebooks",
                                  "sellingPrice": %s,
                                  "costPrice": 1.50,
                                  "unit": "piece",
                                  "sku": "%s",
                                  "stockQuantity": %d
                                }
                                """.formatted(name, price, sku, stock)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }

    private record RegisterPayload(String fullName, String email, String password) {
    }

    private record BusinessPayload(String name, String businessType) {
    }
}

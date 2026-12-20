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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProductControllerTest {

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
    void unauthenticatedProductRequestsReturn401() throws Exception {
        mockMvc.perform(get("/api/businesses/1/products"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/businesses/1/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void fullProductLifecycleSeparatesBakeryAndStationeryAndEnforcesOwnership() throws Exception {
        String ownerOneToken = registerOwnerAndGetToken("Amina Khan", "amina@smartbiz.com", "secret123");
        String ownerTwoToken = registerOwnerAndGetToken("Bilal Ahmed", "bilal@smartbiz.com", "secret123");

        long bakeryId = createBusinessAndGetId(ownerOneToken, "Golden Crust", "BAKERY");
        long stationeryId = createBusinessAndGetId(ownerOneToken, "PaperHub", "STATIONERY");

        // Add Bakery Product
        MvcResult bakeryProdRes = mockMvc.perform(post("/api/businesses/" + bakeryId + "/products")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Artisan Sourdough",
                                  "category": "Breads",
                                  "sellingPrice": 7.50,
                                  "costPrice": 2.40,
                                  "unit": "loaf",
                                  "description": "Slow fermented sourdough loaf",
                                  "shelfLifeDays": 3,
                                  "perishable": true,
                                  "allergens": "Wheat, Gluten",
                                  "batchSize": 16
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.businessId").value(bakeryId))
                .andExpect(jsonPath("$.businessType").value("BAKERY"))
                .andExpect(jsonPath("$.profitMargin").value(5.10))
                .andExpect(jsonPath("$.shelfLifeDays").value(3))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();

        long bakeryProductId = objectMapper.readTree(bakeryProdRes.getResponse().getContentAsString()).get("id").asLong();

        // Add Stationery Product
        MvcResult stationeryProdRes = mockMvc.perform(post("/api/businesses/" + stationeryId + "/products")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "A4 Hardcover Notebook",
                                  "category": "Notebooks",
                                  "sellingPrice": 6.00,
                                  "costPrice": 2.80,
                                  "unit": "piece",
                                  "description": "200 ruled pages",
                                  "sku": "nb-a4-200",
                                  "brand": "Classmate",
                                  "packSize": 1,
                                  "variant": "Ruled Black"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.businessId").value(stationeryId))
                .andExpect(jsonPath("$.businessType").value("STATIONERY"))
                .andExpect(jsonPath("$.sku").value("NB-A4-200"))
                .andExpect(jsonPath("$.brand").value("Classmate"))
                .andReturn();

        long stationeryProductId = objectMapper.readTree(stationeryProdRes.getResponse().getContentAsString()).get("id").asLong();

        // Products are strictly separated per business
        mockMvc.perform(get("/api/businesses/" + bakeryId + "/products")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(bakeryProductId));

        mockMvc.perform(get("/api/businesses/" + stationeryId + "/products")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(stationeryProductId));

        // Cross-business product lookup returns 404
        mockMvc.perform(get("/api/businesses/" + bakeryId + "/products/" + stationeryProductId)
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isNotFound());

        // Cross-owner access returns 403 Forbidden
        mockMvc.perform(get("/api/businesses/" + bakeryId + "/products")
                        .header("Authorization", "Bearer " + ownerTwoToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/businesses/" + bakeryId + "/products")
                        .header("Authorization", "Bearer " + ownerTwoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Unauthorized Bread",
                                  "category": "Breads",
                                  "sellingPrice": 4.00,
                                  "costPrice": 1.00,
                                  "unit": "loaf"
                                }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/businesses/" + bakeryId + "/products/" + bakeryProductId)
                        .header("Authorization", "Bearer " + ownerTwoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Hijacked Bread",
                                  "category": "Breads",
                                  "sellingPrice": 4.00,
                                  "costPrice": 1.00,
                                  "unit": "loaf"
                                }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/businesses/" + bakeryId + "/products/" + bakeryProductId + "/deactivate")
                        .header("Authorization", "Bearer " + ownerTwoToken))
                .andExpect(status().isForbidden());

        // Owner updates Bakery product
        mockMvc.perform(put("/api/businesses/" + bakeryId + "/products/" + bakeryProductId)
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Artisan Sourdough Grande",
                                  "category": "Breads",
                                  "sellingPrice": 8.50,
                                  "costPrice": 2.50,
                                  "unit": "loaf",
                                  "description": "Extra large sourdough",
                                  "shelfLifeDays": 4,
                                  "perishable": true,
                                  "allergens": "Wheat",
                                  "batchSize": 10
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Artisan Sourdough Grande"))
                .andExpect(jsonPath("$.sellingPrice").value(8.50))
                .andExpect(jsonPath("$.profitMargin").value(6.00));

        // Deactivate Bakery product and verify active=true / active=false filters
        mockMvc.perform(patch("/api/businesses/" + bakeryId + "/products/" + bakeryProductId + "/deactivate")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(get("/api/businesses/" + bakeryId + "/products?active=true")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(get("/api/businesses/" + bakeryId + "/products?active=false")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].active").value(false));

        // Reactivate and soft-delete via DELETE alias
        mockMvc.perform(patch("/api/businesses/" + bakeryId + "/products/" + bakeryProductId + "/activate")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        mockMvc.perform(delete("/api/businesses/" + bakeryId + "/products/" + bakeryProductId)
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void validatesRequiredFieldsPricesAndTypeSpecificRules() throws Exception {
        String token = registerOwnerAndGetToken("Sara Ali", "sara@smartbiz.com", "secret123");
        long bakeryId = createBusinessAndGetId(token, "Sweet Oven", "BAKERY");

        // Missing required fields & negative/zero prices
        mockMvc.perform(post("/api/businesses/" + bakeryId + "/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "",
                                  "category": "",
                                  "sellingPrice": 0,
                                  "costPrice": -1,
                                  "unit": ""
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.category").exists())
                .andExpect(jsonPath("$.errors.sellingPrice").exists())
                .andExpect(jsonPath("$.errors.costPrice").exists())
                .andExpect(jsonPath("$.errors.unit").exists());

        // Stationery-specific fields rejected on Bakery
        mockMvc.perform(post("/api/businesses/" + bakeryId + "/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Chocolate Muffin",
                                  "category": "Pastries",
                                  "sellingPrice": 3.00,
                                  "costPrice": 1.10,
                                  "unit": "piece",
                                  "sku": "MUF-01"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        "Stationery fields (sku, brand, packSize, variant) are not applicable to a BAKERY business"
                ));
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

    private record RegisterPayload(String fullName, String email, String password) {
    }

    private record BusinessPayload(String name, String businessType) {
    }
}

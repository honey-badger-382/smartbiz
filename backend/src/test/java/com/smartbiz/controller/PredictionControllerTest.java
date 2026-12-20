package com.smartbiz.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbiz.repository.BusinessRepository;
import com.smartbiz.repository.InventoryAdjustmentRepository;
import com.smartbiz.repository.InventoryRepository;
import com.smartbiz.repository.PredictionRepository;
import com.smartbiz.repository.ProductRepository;
import com.smartbiz.repository.SaleRepository;
import com.smartbiz.repository.UserRepository;
import com.smartbiz.service.AiPredictionClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PredictionControllerTest {

    @TestConfiguration
    static class StubAiConfig {
        @Bean
        @Primary
        AiPredictionClient stubAiPredictionClient() {
            return command -> {
                int predictedDemand = 20;
                int additional = Math.max(0, predictedDemand - command.currentStock());
                String dataSource = command.useDemoFallback() ? "DEMO_SYNTHETIC" : "BASELINE_REAL_DATA";
                boolean isDemo = command.useDemoFallback();
                String msg = additional > 0
                        ? "Consider preparing " + additional + " additional units."
                        : "Current stock covers estimated demand.";
                return new AiPredictionClient.AiPredictionResult(
                        command.businessId(),
                        command.productId(),
                        command.productName(),
                        command.targetDate().toString(),
                        command.currentStock(),
                        predictedDemand,
                        additional,
                        msg,
                        isDemo ? "RandomForestRegressor" : "MovingAverageBaseline",
                        dataSource,
                        isDemo,
                        new BigDecimal("1.4500"),
                        new BigDecimal("1.9200"),
                        new BigDecimal("2.3000"),
                        command.historicalSales().size(),
                        isDemo ? "DEMONSTRATION DATA: Not real store sales." : "Estimates are not guaranteed."
                );
            };
        }
    }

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
    void unauthenticatedRequestsReturn401() throws Exception {
        mockMvc.perform(get("/api/businesses/1/predictions"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/businesses/1/predictions/products/1"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void bakeryPredictionPersistsResultRejectsStationeryAndEnforcesOwnership() throws Exception {
        String ownerOneToken = registerOwnerAndGetToken("Amina Khan", "amina@smartbiz.com", "secret123");
        String ownerTwoToken = registerOwnerAndGetToken("Bilal Ahmed", "bilal@smartbiz.com", "secret123");

        long bakeryId = createBusinessAndGetId(ownerOneToken, "Golden Crust", "BAKERY");
        long stationeryId = createBusinessAndGetId(ownerOneToken, "PaperHub", "STATIONERY");

        long cakeId = createProduct(ownerOneToken, bakeryId, "Chocolate Cake", "Cakes", "24.00", 15);
        long penId = createProduct(ownerOneToken, stationeryId, "Gel Pen", "Pens", "2.00", 10);

        // Record a real sale so historicalSales has 1 day
        mockMvc.perform(post("/api/businesses/" + bakeryId + "/sales")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":" + cakeId + ",\"quantity\":2}]}"))
                .andExpect(status().isCreated());
        // Remaining stock is 13; predicted demand is 20 -> recommended additional units = 7
        mockMvc.perform(post("/api/businesses/" + bakeryId + "/predictions/products/" + cakeId)
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"useDemoFallback\": true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.businessId").value(bakeryId))
                .andExpect(jsonPath("$.productId").value(cakeId))
                .andExpect(jsonPath("$.productName").value("Chocolate Cake"))
                .andExpect(jsonPath("$.currentStock").value(13))
                .andExpect(jsonPath("$.predictedDemand").value(20))
                .andExpect(jsonPath("$.recommendedAdditionalUnits").value(7))
                .andExpect(jsonPath("$.dataSource").value("DEMO_SYNTHETIC"))
                .andExpect(jsonPath("$.demoData").value(true));

        // Verify saved in predictions table via GET endpoint
        mockMvc.perform(get("/api/businesses/" + bakeryId + "/predictions")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].productName").value("Chocolate Cake"));

        // Stationery businesses must NOT use Bakery ML prediction (400 Bad Request)
        mockMvc.perform(post("/api/businesses/" + stationeryId + "/predictions/products/" + penId)
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/businesses/" + stationeryId + "/predictions")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isBadRequest());

        // Cross-owner access rejected (403 Forbidden)
        mockMvc.perform(post("/api/businesses/" + bakeryId + "/predictions/products/" + cakeId)
                        .header("Authorization", "Bearer " + ownerTwoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/businesses/" + bakeryId + "/predictions")
                        .header("Authorization", "Bearer " + ownerTwoToken))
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
                                  "costPrice": 5.00,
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

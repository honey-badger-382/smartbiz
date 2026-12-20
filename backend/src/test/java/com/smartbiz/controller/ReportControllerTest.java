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
class ReportControllerTest {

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
    void unauthenticatedReportRequestsReturn401() throws Exception {
        mockMvc.perform(get("/api/businesses/1/reports"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void generatesIsolatedReportsForBakeryAndStationeryWithEmptyStatesAndSecurity() throws Exception {
        String ownerOneToken = registerOwnerAndGetToken("Amina Khan", "amina@smartbiz.com", "secret123");
        String ownerTwoToken = registerOwnerAndGetToken("Bilal Ahmed", "bilal@smartbiz.com", "secret123");

        long bakeryId = createBusinessAndGetId(ownerOneToken, "Golden Crust", "BAKERY");
        long stationeryId = createBusinessAndGetId(ownerOneToken, "PaperHub", "STATIONERY");

        // Empty-state reports work cleanly for a brand-new business
        mockMvc.perform(get("/api/businesses/" + stationeryId + "/reports")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.salesSummary.totalOrders").value(0))
                .andExpect(jsonPath("$.salesSummary.totalRevenue").value(0.00))
                .andExpect(jsonPath("$.dailySales", hasSize(0)))
                .andExpect(jsonPath("$.productSales", hasSize(0)))
                .andExpect(jsonPath("$.inventory", hasSize(0)))
                .andExpect(jsonPath("$.lowStockItems", hasSize(0)))
                .andExpect(jsonPath("$.bakeryPredictionReportAvailable").value(false))
                .andExpect(jsonPath("$.bakeryPredictions", hasSize(0)));

        // Stationery must reject /bakery-predictions sub-endpoint (400)
        mockMvc.perform(get("/api/businesses/" + stationeryId + "/reports/bakery-predictions")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isBadRequest());

        long cakeId = createProduct(ownerOneToken, bakeryId, "Chocolate Cake", "Cakes", "20.00", 10);
        long breadId = createProduct(ownerOneToken, bakeryId, "Sourdough Loaf", "Breads", "5.00", 8);
        long penId = createProduct(ownerOneToken, stationeryId, "Gel Pen", "Pens", "2.00", 10);

        // Set min stock so bread (8 -> 6 after sale) triggers low stock when min is 7
        mockMvc.perform(patch("/api/businesses/" + bakeryId + "/inventory/" + breadId + "/min-stock")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"minStockQuantity\": 7}"))
                .andExpect(status().isOk());

        // Record Bakery sale: 1 cake ($20) + 2 bread ($10) = $30, 3 units
        mockMvc.perform(post("/api/businesses/" + bakeryId + "/sales")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "paymentMethod": "CARD",
                                  "items": [
                                    { "productId": %d, "quantity": 1 },
                                    { "productId": %d, "quantity": 2 }
                                  ]
                                }
                                """.formatted(cakeId, breadId)))
                .andExpect(status().isCreated());

        // Record Stationery sale: 3 pens ($6)
        mockMvc.perform(post("/api/businesses/" + stationeryId + "/sales")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":" + penId + ",\"quantity\":3}]}"))
                .andExpect(status().isCreated());

        // Verify Bakery combined report isolates Bakery data
        mockMvc.perform(get("/api/businesses/" + bakeryId + "/reports")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.businessType").value("BAKERY"))
                .andExpect(jsonPath("$.salesSummary.totalOrders").value(1))
                .andExpect(jsonPath("$.salesSummary.totalUnitsSold").value(3))
                .andExpect(jsonPath("$.salesSummary.totalRevenue").value(30.00))
                .andExpect(jsonPath("$.dailySales", hasSize(1)))
                .andExpect(jsonPath("$.productSales", hasSize(2)))
                .andExpect(jsonPath("$.productSales[0].productName").value("Chocolate Cake"))
                .andExpect(jsonPath("$.inventory", hasSize(2)))
                .andExpect(jsonPath("$.lowStockItems", hasSize(1)))
                .andExpect(jsonPath("$.lowStockItems[0].productName").value("Sourdough Loaf"))
                .andExpect(jsonPath("$.bakeryPredictionReportAvailable").value(true));

        // Verify Stationery report isolates Stationery data
        mockMvc.perform(get("/api/businesses/" + stationeryId + "/reports")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.businessType").value("STATIONERY"))
                .andExpect(jsonPath("$.salesSummary.totalOrders").value(1))
                .andExpect(jsonPath("$.salesSummary.totalRevenue").value(6.00))
                .andExpect(jsonPath("$.productSales", hasSize(1)))
                .andExpect(jsonPath("$.productSales[0].productName").value("Gel Pen"))
                .andExpect(jsonPath("$.bakeryPredictionReportAvailable").value(false));

        // Sub-endpoints return expected slices
        mockMvc.perform(get("/api/businesses/" + bakeryId + "/reports/daily-sales")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(get("/api/businesses/" + bakeryId + "/reports/product-sales")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        mockMvc.perform(get("/api/businesses/" + bakeryId + "/reports/low-stock")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        // Cross-owner access blocked (403 Forbidden)
        mockMvc.perform(get("/api/businesses/" + bakeryId + "/reports")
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

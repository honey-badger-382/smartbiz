package com.smartbiz.controller;

import com.fasterxml.jackson.databind.JsonNode;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BusinessControllerTest {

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
    void unauthenticatedRequestsAreRejectedWith401() throws Exception {
        mockMvc.perform(get("/api/businesses"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(post("/api/businesses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Test Bakery\",\"businessType\":\"BAKERY\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/businesses/1"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/businesses/1/select"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void ownerCanRegisterMultipleBusinessesSelectBakeryOrStationeryAndEnforceIsolation() throws Exception {
        String ownerOneToken = registerOwnerAndGetToken("Amina Khan", "amina@smartbiz.com", "secret123");
        String ownerTwoToken = registerOwnerAndGetToken("Bilal Ahmed", "bilal@smartbiz.com", "secret123");

        // Owner 1 registers a Bakery
        MvcResult bakeryResult = mockMvc.perform(post("/api/businesses")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Golden Crust Bakery",
                                  "businessType": "BAKERY",
                                  "description": "Sourdough loaves and croissants",
                                  "address": "10 Baker Street",
                                  "phone": "+1 555-0101"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Golden Crust Bakery"))
                .andExpect(jsonPath("$.businessType").value("BAKERY"))
                .andReturn();

        JsonNode bakeryJson = objectMapper.readTree(bakeryResult.getResponse().getContentAsString());
        long bakeryId = bakeryJson.get("id").asLong();

        mockMvc.perform(get("/api/businesses/" + bakeryId)
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dashboardRoute").value("/dashboard/bakery/" + bakeryId));

        // Owner 1 registers a second business (Stationery)
        MvcResult stationeryResult = mockMvc.perform(post("/api/businesses")
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "PaperHub Stationery",
                                  "businessType": "stationery",
                                  "description": "Notebooks and office pens",
                                  "address": "22 Ink Avenue",
                                  "phone": "+1 555-0202"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("PaperHub Stationery"))
                .andExpect(jsonPath("$.businessType").value("STATIONERY"))
                .andReturn();

        long stationeryId = objectMapper.readTree(stationeryResult.getResponse().getContentAsString()).get("id").asLong();

        // Owner 1 sees both businesses; Owner 2 sees zero
        mockMvc.perform(get("/api/businesses")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        mockMvc.perform(get("/api/businesses")
                        .header("Authorization", "Bearer " + ownerTwoToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Selecting Bakery and Stationery returns their respective dashboard routes
        mockMvc.perform(post("/api/businesses/" + bakeryId + "/select")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(bakeryId))
                .andExpect(jsonPath("$.dashboardRoute").value("/dashboard/bakery/" + bakeryId));

        mockMvc.perform(post("/api/businesses/" + stationeryId + "/select")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(stationeryId))
                .andExpect(jsonPath("$.dashboardRoute").value("/dashboard/stationery/" + stationeryId));

        // Owner 2 cannot view, select, update, or delete Owner 1's business (403 Forbidden)
        mockMvc.perform(get("/api/businesses/" + bakeryId)
                        .header("Authorization", "Bearer " + ownerTwoToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(post("/api/businesses/" + bakeryId + "/select")
                        .header("Authorization", "Bearer " + ownerTwoToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/businesses/" + bakeryId)
                        .header("Authorization", "Bearer " + ownerTwoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hijacked Store\",\"businessType\":\"STATIONERY\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/businesses/" + bakeryId)
                        .header("Authorization", "Bearer " + ownerTwoToken))
                .andExpect(status().isForbidden());

        // Owner 1 can update and delete their own business
        mockMvc.perform(put("/api/businesses/" + bakeryId)
                        .header("Authorization", "Bearer " + ownerOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Golden Crust Artisan Bakery",
                                  "businessType": "BAKERY",
                                  "description": "Updated description",
                                  "address": "10 Baker Street",
                                  "phone": "+1 555-9999"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Golden Crust Artisan Bakery"))
                .andExpect(jsonPath("$.phone").value("+1 555-9999"));

        mockMvc.perform(delete("/api/businesses/" + bakeryId)
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(bakeryId));

        mockMvc.perform(get("/api/businesses")
                        .header("Authorization", "Bearer " + ownerOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(stationeryId));
    }

    @Test
    void validationAndErrorHandlingReturn400And404() throws Exception {
        String token = registerOwnerAndGetToken("Sara Ali", "sara@smartbiz.com", "secret123");

        // Invalid businessType
        mockMvc.perform(post("/api/businesses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Coffee Spot\",\"businessType\":\"CAFE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Malformed request or invalid businessType (expected BAKERY or STATIONERY)"));

        // Blank name & missing businessType
        mockMvc.perform(post("/api/businesses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.businessType").exists());

        // Missing business ID -> 404
        mockMvc.perform(get("/api/businesses/999999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        // Non-numeric ID -> 400
        mockMvc.perform(get("/api/businesses/not-a-number")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    private String registerOwnerAndGetToken(String fullName, String email, String password) throws Exception {
        String body = objectMapper.writeValueAsString(new RegisterPayload(fullName, email, password));
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    private record RegisterPayload(String fullName, String email, String password) {
    }
}

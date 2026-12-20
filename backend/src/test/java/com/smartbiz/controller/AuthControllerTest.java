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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthControllerTest {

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
    void registerLoginMeAndProtectedVerifyFlowWorksAndRejectsInvalidRequests() throws Exception {
        // Register owner
        MvcResult regRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Amina Khan",
                                  "email": "Amina@SmartBiz.com",
                                  "password": "password123"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.email").value("amina@smartbiz.com"))
                .andExpect(jsonPath("$.user.role").value("OWNER"))
                .andReturn();

        String regToken = objectMapper.readTree(regRes.getResponse().getContentAsString()).get("token").asText();

        // Duplicate email returns 409 Conflict
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Amina Duplicate",
                                  "email": "amina@smartbiz.com",
                                  "password": "password123"
                                }
                                """))
                .andExpect(status().isConflict());

        // Login with valid credentials
        MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "amina@smartbiz.com",
                                  "password": "password123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.fullName").value("Amina Khan"))
                .andReturn();

        String loginToken = objectMapper.readTree(loginRes.getResponse().getContentAsString()).get("token").asText();

        // Wrong password returns 401
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "amina@smartbiz.com",
                                  "password": "wrongpassword"
                                }
                                """))
                .andExpect(status().isUnauthorized());

        // /api/auth/me and /api/owner/verify succeed with JWT and fail without JWT
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + regToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("amina@smartbiz.com"));

        mockMvc.perform(get("/api/owner/verify")
                        .header("Authorization", "Bearer " + loginToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("amina@smartbiz.com"));

        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").exists());
    }
}

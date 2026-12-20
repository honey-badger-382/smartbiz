package com.smartbiz.controller;

import com.smartbiz.entity.Business;
import com.smartbiz.entity.BusinessType;
import com.smartbiz.exception.ServiceUnavailableException;
import com.smartbiz.service.BusinessService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.util.Map;

@RestController
@RequestMapping("/api/businesses/{businessId}/stationery/predictions")
public class StationeryPredictionController {

    private final BusinessService businessService;
    private final RestClient restClient;
    private final String aiServiceUrl;

    public StationeryPredictionController(
            BusinessService businessService,
            RestClient.Builder restClientBuilder,
            @Value("${app.ai-service.url:http://localhost:8000}") String aiServiceUrl
    ) {
        this.businessService = businessService;
        this.aiServiceUrl = aiServiceUrl;
        HttpClient http11Client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .build();
        this.restClient = restClientBuilder
                .baseUrl(aiServiceUrl)
                .requestFactory(new JdkClientHttpRequestFactory(http11Client))
                .build();
    }

    private void assertStationery(String ownerEmail, Long businessId) {
        Business biz = businessService.loadOwnedBusiness(ownerEmail, businessId);
        if (biz.getBusinessType() != BusinessType.STATIONERY) {
            throw new IllegalArgumentException("Stationery predictions are available exclusively for STATIONERY businesses");
        }
    }

    @PostMapping("/stock-requirements")
    public ResponseEntity<Map> stockRequirements(
            @PathVariable Long businessId,
            @RequestBody(required = false) Map<String, Object> body,
            Authentication authentication
    ) {
        assertStationery(authentication.getName(), businessId);
        try {
            Map result = restClient.post()
                    .uri("/api/ml/stationery/stock-requirements/" + businessId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body != null ? body : Map.of("confirmed_incoming", Map.of()))
                    .retrieve()
                    .body(Map.class);
            return ResponseEntity.ok(result);
        } catch (RestClientException ex) {
            throw new ServiceUnavailableException("Stationery ML service unavailable at " + aiServiceUrl, ex);
        }
    }

    @GetMapping("/product-performance")
    public ResponseEntity<Map> productPerformance(
            @PathVariable Long businessId,
            Authentication authentication
    ) {
        assertStationery(authentication.getName(), businessId);
        return forwardGet("/api/ml/stationery/product-performance/" + businessId);
    }

    @GetMapping("/financial-forecast")
    public ResponseEntity<Map> financialForecast(
            @PathVariable Long businessId,
            Authentication authentication
    ) {
        assertStationery(authentication.getName(), businessId);
        return forwardGet("/api/ml/stationery/financial-forecast/" + businessId);
    }

    @GetMapping("/stock-completion-days")
    public ResponseEntity<Map> stockCompletionDays(
            @PathVariable Long businessId,
            Authentication authentication
    ) {
        assertStationery(authentication.getName(), businessId);
        return forwardGet("/api/ml/stationery/stock-completion-days/" + businessId);
    }

    @GetMapping("/selling-price-recommendations")
    public ResponseEntity<Map> sellingPriceRecommendations(
            @PathVariable Long businessId,
            Authentication authentication
    ) {
        assertStationery(authentication.getName(), businessId);
        return forwardGet("/api/ml/stationery/selling-price-recommendations/" + businessId);
    }

    @GetMapping("/market-prices")
    public ResponseEntity<Map> marketPrices(
            @PathVariable Long businessId,
            @RequestParam(required = false) String area,
            Authentication authentication
    ) {
        assertStationery(authentication.getName(), businessId);
        String uri = "/api/ml/stationery/market-prices" + (area != null && !area.isBlank() ? "?area=" + area : "");
        return forwardGet(uri);
    }

    private ResponseEntity<Map> forwardGet(String uri) {
        try {
            Map result = restClient.get().uri(uri).retrieve().body(Map.class);
            return ResponseEntity.ok(result);
        } catch (RestClientException ex) {
            throw new ServiceUnavailableException("Stationery ML service unavailable at " + aiServiceUrl, ex);
        }
    }
}

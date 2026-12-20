package com.smartbiz.controller;

import com.smartbiz.dto.PredictionRequest;
import com.smartbiz.dto.PredictionResponse;
import com.smartbiz.service.PredictionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/businesses/{businessId}/predictions")
public class PredictionController {

    private final PredictionService predictionService;

    public PredictionController(PredictionService predictionService) {
        this.predictionService = predictionService;
    }

    @PostMapping("/products/{productId}")
    public ResponseEntity<PredictionResponse> generatePrediction(
            @PathVariable Long businessId,
            @PathVariable Long productId,
            @RequestBody(required = false) PredictionRequest request,
            Authentication authentication
    ) {
        PredictionResponse created = predictionService.predictAndSave(
                authentication.getName(),
                businessId,
                productId,
                request
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public ResponseEntity<List<PredictionResponse>> listPredictions(
            @PathVariable Long businessId,
            @RequestParam(required = false) Long productId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                predictionService.listForBusiness(authentication.getName(), businessId, productId)
        );
    }
}

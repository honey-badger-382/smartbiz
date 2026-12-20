package com.smartbiz.controller;

import com.smartbiz.service.PurchaseService;
import com.smartbiz.service.PurchaseService.PurchaseRequest;
import com.smartbiz.service.PurchaseService.PurchaseResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/businesses/{businessId}/purchases")
public class PurchaseController {

    private final PurchaseService purchaseService;

    public PurchaseController(PurchaseService purchaseService) {
        this.purchaseService = purchaseService;
    }

    @GetMapping
    public ResponseEntity<List<PurchaseResponse>> listPurchases(
            @PathVariable Long businessId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(purchaseService.listPurchases(authentication.getName(), businessId));
    }

    @PostMapping
    public ResponseEntity<PurchaseResponse> recordPurchase(
            @PathVariable Long businessId,
            @RequestBody PurchaseRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(purchaseService.recordPurchase(authentication.getName(), businessId, request));
    }
}

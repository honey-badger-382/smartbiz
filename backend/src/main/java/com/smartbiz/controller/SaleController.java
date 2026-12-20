package com.smartbiz.controller;

import com.smartbiz.dto.SaleRequest;
import com.smartbiz.dto.SaleResponse;
import com.smartbiz.service.SaleService;
import jakarta.validation.Valid;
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
@RequestMapping("/api/businesses/{businessId}/sales")
public class SaleController {

    private final SaleService saleService;

    public SaleController(SaleService saleService) {
        this.saleService = saleService;
    }

    @PostMapping
    public ResponseEntity<SaleResponse> createSale(
            @PathVariable Long businessId,
            @Valid @RequestBody SaleRequest request,
            Authentication authentication
    ) {
        SaleResponse created = saleService.createSale(authentication.getName(), businessId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public ResponseEntity<List<SaleResponse>> listSales(
            @PathVariable Long businessId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(saleService.listSalesForBusiness(authentication.getName(), businessId));
    }

    @GetMapping("/{saleId}")
    public ResponseEntity<SaleResponse> getSale(
            @PathVariable Long businessId,
            @PathVariable Long saleId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(saleService.getSaleForBusiness(authentication.getName(), businessId, saleId));
    }
}

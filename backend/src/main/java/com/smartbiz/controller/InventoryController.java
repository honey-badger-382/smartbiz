package com.smartbiz.controller;

import com.smartbiz.dto.InventoryAdjustmentResponse;
import com.smartbiz.dto.InventoryItemResponse;
import com.smartbiz.dto.InventorySummaryResponse;
import com.smartbiz.dto.MinStockRequest;
import com.smartbiz.dto.StockAdjustmentRequest;
import com.smartbiz.service.InventoryService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/businesses/{businessId}/inventory")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping
    public ResponseEntity<List<InventoryItemResponse>> listInventory(
            @PathVariable Long businessId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(inventoryService.listInventory(authentication.getName(), businessId));
    }

    @GetMapping("/summary")
    public ResponseEntity<InventorySummaryResponse> getSummary(
            @PathVariable Long businessId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(inventoryService.getSummary(authentication.getName(), businessId));
    }

    @GetMapping("/low-stock")
    public ResponseEntity<List<InventoryItemResponse>> listLowStock(
            @PathVariable Long businessId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(inventoryService.listLowStock(authentication.getName(), businessId));
    }

    @GetMapping("/adjustments")
    public ResponseEntity<List<InventoryAdjustmentResponse>> listAdjustments(
            @PathVariable Long businessId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(inventoryService.listAdjustments(authentication.getName(), businessId));
    }

    @PostMapping("/{productId}/adjust")
    public ResponseEntity<InventoryItemResponse> adjustStock(
            @PathVariable Long businessId,
            @PathVariable Long productId,
            @Valid @RequestBody StockAdjustmentRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                inventoryService.adjustStock(authentication.getName(), businessId, productId, request)
        );
    }

    @PatchMapping("/{productId}/min-stock")
    public ResponseEntity<InventoryItemResponse> updateMinStock(
            @PathVariable Long businessId,
            @PathVariable Long productId,
            @Valid @RequestBody MinStockRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                inventoryService.updateMinStock(authentication.getName(), businessId, productId, request)
        );
    }
}

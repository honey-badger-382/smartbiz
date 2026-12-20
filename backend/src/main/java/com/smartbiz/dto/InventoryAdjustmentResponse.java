package com.smartbiz.dto;

import com.smartbiz.entity.InventoryAdjustment;

import java.time.Instant;

public record InventoryAdjustmentResponse(
        Long id,
        Long businessId,
        Long productId,
        String productName,
        String unit,
        int previousQuantity,
        int adjustmentChange,
        int newQuantity,
        String reason,
        Instant adjustedAt
) {
    public static InventoryAdjustmentResponse from(InventoryAdjustment adj) {
        return new InventoryAdjustmentResponse(
                adj.getId(),
                adj.getBusiness().getId(),
                adj.getProduct().getId(),
                adj.getProduct().getName(),
                adj.getProduct().getUnit(),
                adj.getPreviousQuantity(),
                adj.getAdjustmentChange(),
                adj.getNewQuantity(),
                adj.getReason(),
                adj.getAdjustedAt()
        );
    }
}

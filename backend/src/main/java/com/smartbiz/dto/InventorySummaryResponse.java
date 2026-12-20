package com.smartbiz.dto;

public record InventorySummaryResponse(
        Long businessId,
        int totalProducts,
        int activeProducts,
        int totalUnitsInStock,
        int lowStockCount,
        int outOfStockCount
) {
}

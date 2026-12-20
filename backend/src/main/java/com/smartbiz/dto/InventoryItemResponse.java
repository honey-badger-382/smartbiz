package com.smartbiz.dto;

import com.smartbiz.entity.Inventory;
import com.smartbiz.entity.Product;

import java.time.Instant;

public record InventoryItemResponse(
        Long id,
        Long businessId,
        Long productId,
        String productName,
        String category,
        String unit,
        boolean active,
        int quantity,
        int minStockQuantity,
        int shortfall,
        boolean lowStock,
        Instant updatedAt
) {
    public static InventoryItemResponse from(Product product, Inventory inventory) {
        int qty = inventory != null && inventory.getQuantity() != null ? inventory.getQuantity() : 0;
        int minQty = inventory != null && inventory.getMinStockQuantity() != null
                ? inventory.getMinStockQuantity()
                : 0;
        boolean isActive = Boolean.TRUE.equals(product.getActive());
        int shortfall = isActive ? Math.max(0, minQty - qty) : 0;
        boolean isLowStock = isActive && qty < minQty;
        return new InventoryItemResponse(
                inventory != null ? inventory.getId() : null,
                product.getBusiness().getId(),
                product.getId(),
                product.getName(),
                product.getCategory(),
                product.getUnit(),
                isActive,
                qty,
                minQty,
                shortfall,
                isLowStock,
                inventory != null ? inventory.getUpdatedAt() : product.getUpdatedAt()
        );
    }
}

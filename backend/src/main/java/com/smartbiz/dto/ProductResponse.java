package com.smartbiz.dto;

import com.smartbiz.entity.BusinessType;
import com.smartbiz.entity.Product;

import java.math.BigDecimal;
import java.time.Instant;

public record ProductResponse(
        Long id,
        Long businessId,
        BusinessType businessType,
        String name,
        String category,
        BigDecimal sellingPrice,
        BigDecimal costPrice,
        BigDecimal profitMargin,
        String unit,
        String description,
        boolean active,
        Integer shelfLifeDays,
        Boolean perishable,
        String allergens,
        Integer batchSize,
        String sku,
        String brand,
        Integer packSize,
        String variant,
        Integer stockQuantity,
        Instant createdAt,
        Instant updatedAt
) {
    public static ProductResponse from(Product product) {
        return from(product, 0);
    }

    public static ProductResponse from(Product product, Integer stockQuantity) {
        BigDecimal margin = product.getSellingPrice().subtract(product.getCostPrice());
        return new ProductResponse(
                product.getId(),
                product.getBusiness().getId(),
                product.getBusiness().getBusinessType(),
                product.getName(),
                product.getCategory(),
                product.getSellingPrice(),
                product.getCostPrice(),
                margin,
                product.getUnit(),
                product.getDescription(),
                Boolean.TRUE.equals(product.getActive()),
                product.getShelfLifeDays(),
                product.getPerishable(),
                product.getAllergens(),
                product.getBatchSize(),
                product.getSku(),
                product.getBrand(),
                product.getPackSize(),
                product.getVariant(),
                stockQuantity != null ? stockQuantity : 0,
                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }
}

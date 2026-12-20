package com.smartbiz.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ProductRequest(
        @NotBlank(message = "Product name is required")
        @Size(min = 2, max = 150, message = "Product name must be between 2 and 150 characters")
        String name,

        @NotBlank(message = "Category is required")
        @Size(min = 2, max = 80, message = "Category must be between 2 and 80 characters")
        String category,

        @NotNull(message = "Selling price is required")
        @DecimalMin(value = "0.01", message = "Selling price must be greater than 0")
        @Digits(integer = 8, fraction = 2, message = "Selling price must have at most 8 integer digits and 2 decimals")
        BigDecimal sellingPrice,

        @NotNull(message = "Cost price is required")
        @DecimalMin(value = "0.00", message = "Cost price must be 0 or greater")
        @Digits(integer = 8, fraction = 2, message = "Cost price must have at most 8 integer digits and 2 decimals")
        BigDecimal costPrice,

        @NotBlank(message = "Unit is required")
        @Size(min = 1, max = 30, message = "Unit must be between 1 and 30 characters")
        String unit,

        @Size(max = 500, message = "Description must not exceed 500 characters")
        String description,

        // Bakery-specific fields
        @Min(value = 1, message = "Shelf life days must be at least 1")
        Integer shelfLifeDays,

        Boolean perishable,

        @Size(max = 255, message = "Allergens must not exceed 255 characters")
        String allergens,

        @Min(value = 1, message = "Batch size must be at least 1")
        Integer batchSize,

        // Stationery-specific fields
        @Size(max = 60, message = "SKU must not exceed 60 characters")
        String sku,

        @Size(max = 100, message = "Brand must not exceed 100 characters")
        String brand,

        @Min(value = 1, message = "Pack size must be at least 1")
        Integer packSize,

        @Size(max = 100, message = "Variant must not exceed 100 characters")
        String variant,

        @Min(value = 0, message = "Stock quantity must be 0 or greater")
        Integer stockQuantity
) {
    public ProductRequest(
            String name,
            String category,
            BigDecimal sellingPrice,
            BigDecimal costPrice,
            String unit,
            String description,
            Integer shelfLifeDays,
            Boolean perishable,
            String allergens,
            Integer batchSize,
            String sku,
            String brand,
            Integer packSize,
            String variant
    ) {
        this(
                name,
                category,
                sellingPrice,
                costPrice,
                unit,
                description,
                shelfLifeDays,
                perishable,
                allergens,
                batchSize,
                sku,
                brand,
                packSize,
                variant,
                null
        );
    }
}

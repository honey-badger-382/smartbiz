package com.smartbiz.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record MinStockRequest(
        @NotNull(message = "Minimum stock quantity is required")
        @Min(value = 0, message = "Minimum stock quantity must be 0 or greater")
        Integer minStockQuantity
) {
}

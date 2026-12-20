package com.smartbiz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record StockAdjustmentRequest(
        @NotNull(message = "Quantity change is required")
        Integer quantityChange,

        @NotBlank(message = "Adjustment reason is required")
        @Size(min = 2, max = 255, message = "Reason must be between 2 and 255 characters")
        String reason
) {
}

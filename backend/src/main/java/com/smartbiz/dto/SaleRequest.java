package com.smartbiz.dto;

import com.smartbiz.entity.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SaleRequest(
        @Size(max = 120, message = "Customer name must not exceed 120 characters")
        String customerName,

        PaymentMethod paymentMethod,

        @Size(max = 500, message = "Notes must not exceed 500 characters")
        String notes,

        @NotEmpty(message = "At least one product item is required")
        @Valid
        List<SaleItemRequest> items
) {
}

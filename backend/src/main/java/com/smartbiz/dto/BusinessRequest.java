package com.smartbiz.dto;

import com.smartbiz.entity.BusinessType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record BusinessRequest(
        @NotBlank(message = "Business name is required")
        @Size(min = 2, max = 120, message = "Business name must be between 2 and 120 characters")
        String name,

        @NotNull(message = "Business type is required (BAKERY or STATIONERY)")
        BusinessType businessType,

        @Size(max = 500, message = "Description must not exceed 500 characters")
        String description,

        @Size(max = 255, message = "Address must not exceed 255 characters")
        String address,

        @Size(max = 30, message = "Phone must not exceed 30 characters")
        String phone,

        @Size(max = 150) String shopName,
        @Size(max = 120) String ownerName,
        @Size(max = 30) String contactNumber,
        @Size(max = 150) String localArea,
        @Size(max = 100) String district,
        @Size(max = 100) String state,
        @Size(max = 20) String pinCode,
        @Size(max = 20) String openingTime,
        @Size(max = 20) String closingTime,
        String shopImage,
        @Size(max = 10) String currency,
        BigDecimal safetyStockPct,
        BigDecimal investmentAmount
) {
    public BusinessRequest(
            String name,
            BusinessType businessType,
            String description,
            String address,
            String phone
    ) {
        this(name, businessType, description, address, phone,
                null, null, null, null, null, null, null, null, null, null, null, null, null);
    }
}

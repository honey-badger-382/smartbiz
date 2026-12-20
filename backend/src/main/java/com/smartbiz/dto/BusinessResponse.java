package com.smartbiz.dto;

import com.smartbiz.entity.Business;
import com.smartbiz.entity.BusinessType;

import java.math.BigDecimal;
import java.time.Instant;

public record BusinessResponse(
        Long id,
        Long ownerId,
        String name,
        BusinessType businessType,
        String description,
        String address,
        String phone,
        String shopName,
        String ownerName,
        String contactNumber,
        String localArea,
        String district,
        String state,
        String pinCode,
        String openingTime,
        String closingTime,
        String shopImage,
        String currency,
        BigDecimal safetyStockPct,
        BigDecimal investmentAmount,
        String dashboardRoute,
        Instant createdAt,
        Instant updatedAt
) {
    public static BusinessResponse from(Business business) {
        String route = "/dashboard/" + business.getBusinessType().dashboardPathSegment() + "/" + business.getId();
        return new BusinessResponse(
                business.getId(),
                business.getOwner().getId(),
                business.getName(),
                business.getBusinessType(),
                business.getDescription(),
                business.getAddress(),
                business.getPhone(),
                business.getShopName(),
                business.getOwnerName(),
                business.getContactNumber(),
                business.getLocalArea(),
                business.getDistrict(),
                business.getState(),
                business.getPinCode(),
                business.getOpeningTime(),
                business.getClosingTime(),
                business.getShopImage(),
                business.getCurrency(),
                business.getSafetyStockPct(),
                business.getInvestmentAmount(),
                route,
                business.getCreatedAt(),
                business.getUpdatedAt()
        );
    }
}

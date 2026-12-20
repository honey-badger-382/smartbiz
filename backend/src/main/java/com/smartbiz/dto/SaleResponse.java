package com.smartbiz.dto;

import com.smartbiz.entity.BusinessType;
import com.smartbiz.entity.PaymentMethod;
import com.smartbiz.entity.Sale;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record SaleResponse(
        Long id,
        Long businessId,
        String businessName,
        BusinessType businessType,
        String customerName,
        PaymentMethod paymentMethod,
        String notes,
        BigDecimal totalAmount,
        Instant soldAt,
        Instant createdAt,
        List<SaleItemResponse> items
) {
    public static SaleResponse from(Sale sale) {
        return new SaleResponse(
                sale.getId(),
                sale.getBusiness().getId(),
                sale.getBusiness().getName(),
                sale.getBusiness().getBusinessType(),
                sale.getCustomerName(),
                sale.getPaymentMethod(),
                sale.getNotes(),
                sale.getTotalAmount(),
                sale.getSoldAt(),
                sale.getCreatedAt(),
                sale.getItems().stream().map(SaleItemResponse::from).toList()
        );
    }
}

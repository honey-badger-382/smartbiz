package com.smartbiz.dto;

import com.smartbiz.entity.BusinessType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class ReportDtos {

    private ReportDtos() {
    }

    public record SalesSummary(
            long totalOrders,
            int totalUnitsSold,
            BigDecimal totalRevenue,
            BigDecimal averageOrderValue
    ) {
    }

    public record DailySalesRow(
            LocalDate date,
            long orderCount,
            int unitsSold,
            BigDecimal totalRevenue
    ) {
    }

    public record ProductSalesRow(
            Long productId,
            String productName,
            String category,
            String unit,
            int unitsSold,
            BigDecimal totalRevenue
    ) {
    }

    public record BakeryPredictionRow(
            Long id,
            Long productId,
            String productName,
            String unit,
            LocalDate targetDate,
            int currentStock,
            int predictedDemand,
            int recommendedAdditionalUnits,
            String modelName,
            String dataSource,
            BigDecimal mae,
            Instant createdAt
    ) {
    }

    public record BusinessReportsResponse(
            Long businessId,
            String businessName,
            BusinessType businessType,
            SalesSummary salesSummary,
            List<DailySalesRow> dailySales,
            List<ProductSalesRow> productSales,
            List<InventoryItemResponse> inventory,
            List<InventoryItemResponse> lowStockItems,
            boolean bakeryPredictionReportAvailable,
            List<BakeryPredictionRow> bakeryPredictions
    ) {
    }
}

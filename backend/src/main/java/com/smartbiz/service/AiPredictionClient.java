package com.smartbiz.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface AiPredictionClient {

    AiPredictionResult predictBakeryDemand(AiPredictionCommand command);

    record DailySalePoint(LocalDate saleDate, int quantity) {
    }

    record AiPredictionCommand(
            Long businessId,
            Long productId,
            String productName,
            int currentStock,
            LocalDate targetDate,
            boolean useDemoFallback,
            boolean forceRetrain,
            List<DailySalePoint> historicalSales
    ) {
    }

    record AiPredictionResult(
            Long businessId,
            Long productId,
            String productName,
            String targetDate,
            int currentStock,
            int predictedDemand,
            int recommendedAdditionalUnits,
            String recommendationMessage,
            String modelName,
            String dataSource,
            boolean isDemoData,
            BigDecimal mae,
            BigDecimal rmse,
            BigDecimal baselineMae,
            int historyDaysUsed,
            String disclaimer
    ) {
    }
}

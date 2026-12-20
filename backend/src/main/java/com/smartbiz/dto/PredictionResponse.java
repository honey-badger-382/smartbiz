package com.smartbiz.dto;

import com.smartbiz.entity.Prediction;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record PredictionResponse(
        Long id,
        Long businessId,
        Long productId,
        String productName,
        String unit,
        LocalDate targetDate,
        int currentStock,
        int predictedDemand,
        int recommendedAdditionalUnits,
        String recommendationMessage,
        String modelName,
        String dataSource,
        boolean demoData,
        BigDecimal mae,
        BigDecimal rmse,
        BigDecimal baselineMae,
        int historyDaysUsed,
        String disclaimer,
        Instant createdAt
) {
    public static PredictionResponse from(Prediction prediction, String disclaimer) {
        return new PredictionResponse(
                prediction.getId(),
                prediction.getBusiness().getId(),
                prediction.getProduct().getId(),
                prediction.getProduct().getName(),
                prediction.getProduct().getUnit(),
                prediction.getTargetDate(),
                prediction.getCurrentStock(),
                prediction.getPredictedDemand(),
                prediction.getRecommendedAdditionalUnits(),
                prediction.getRecommendationMessage(),
                prediction.getModelName(),
                prediction.getDataSource(),
                "DEMO_SYNTHETIC".equalsIgnoreCase(prediction.getDataSource()),
                prediction.getMae(),
                prediction.getRmse(),
                prediction.getBaselineMae(),
                prediction.getHistoryDaysUsed(),
                disclaimer,
                prediction.getCreatedAt()
        );
    }
}

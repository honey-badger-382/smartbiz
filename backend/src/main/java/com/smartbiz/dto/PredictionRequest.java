package com.smartbiz.dto;

import java.time.LocalDate;

public record PredictionRequest(
        LocalDate targetDate,
        Boolean useDemoFallback,
        Boolean forceRetrain
) {
}

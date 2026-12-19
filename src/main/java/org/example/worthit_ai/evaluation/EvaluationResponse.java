package org.example.worthit_ai.evaluation;

import java.math.BigDecimal;

public record EvaluationResponse(
        boolean mock,
        String currency,
        BigDecimal estimatedSoldPriceLow,
        BigDecimal estimatedSoldPriceHigh,
        EvaluationResults verdict
) {
}

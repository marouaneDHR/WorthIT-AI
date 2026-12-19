package org.example.worthit_ai.evaluation;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record EvaluationRequest(
        @NotBlank String listingText,
        @NotNull @Positive BigDecimal askingPrice
) {
}

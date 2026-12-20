package org.example.worthit_ai.evaluation;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.web.multipart.MultipartFile;

public record EvaluationRequest(
        MultipartFile picture,
        @NotBlank String listingText,
        @NotNull @Positive BigDecimal askingPrice
) {
}

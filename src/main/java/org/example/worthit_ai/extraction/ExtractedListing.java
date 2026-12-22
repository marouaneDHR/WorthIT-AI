package org.example.worthit_ai.extraction;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ExtractedListing(
        @Size(max = 100) String category,
        @Size(max = 100) String brand,
        @Size(max = 120) String model,
        @Size(max = 120) String variant,
        @Size(max = 100) String condition,
        @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal askingPrice,
        @Pattern(regexp = "[A-Z]{3}") String currency
) {
}

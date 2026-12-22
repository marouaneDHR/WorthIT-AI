package org.example.worthit_ai.marketplace;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SoldComparablesRequest(
        @Size(max = 50) String brand,
        @NotBlank @Size(max = 80) String model,
        @Size(max = 70) String variant,
        @Size(max = 4) List<@NotBlank @Size(max = 20) String> identifyingTerms,
        @NotBlank @Pattern(regexp = "(?i:US|CA|GB|DE|FR|IT|ES|AU)") String market,
        SoldListingSearch.Condition condition,
        @Pattern(regexp = "[0-9]{1,12}") String ebayCategoryId
) {
    SoldListingSearch toSearch(LocalDate today) {
        var attributes = identifyingTerms == null ? List.<String>of() : identifyingTerms;
        var identity = Stream.concat(Stream.of(model, variant), attributes.stream())
                .filter(Objects::nonNull)
                .map(SoldComparablesRequest::normalize)
                .filter(value -> !value.isBlank())
                .distinct()
                .toList();
        var queryTerms = Stream.concat(Stream.ofNullable(brand).map(SoldComparablesRequest::normalize),
                        identity.stream())
                .filter(value -> !value.isBlank())
                .distinct()
                .toList();
        return new SoldListingSearch(String.join(" ", queryTerms), market, today.minusDays(29), today,
                condition, 50, identity, ebayCategoryId);
    }

    private static String normalize(String text) {
        return text.replace(',', ' ').strip().replaceAll("\\s+", " ");
    }
}

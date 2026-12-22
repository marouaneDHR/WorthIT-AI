package org.example.worthit_ai.marketplace;

import java.time.LocalDate;
import java.util.List;

/**
 * A product query in one country (ISO 3166-1 alpha-2), with inclusive sale dates.
 * The asking price belongs to the evaluation and is independent of this search.
 */
public record SoldListingSearch(
        String query,
        String market,
        LocalDate soldFrom,
        LocalDate soldTo,
        Condition condition,
        int limit,
        List<String> requiredTitleTerms,
        String marketplaceCategoryId
) {
    public SoldListingSearch(String query, String market, LocalDate soldFrom, LocalDate soldTo,
                             Condition condition, int limit) {
        this(query, market, soldFrom, soldTo, condition, limit, List.of(), null);
    }

    public SoldListingSearch {
        requiredTitleTerms = List.copyOf(requiredTitleTerms);
    }

    public enum Condition {
        NEW,
        OPEN_BOX,
        REFURBISHED,
        USED,
        FOR_PARTS
    }
}

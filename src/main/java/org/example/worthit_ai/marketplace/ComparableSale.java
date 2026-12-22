package org.example.worthit_ai.marketplace;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.Currency;

/**
 * One provider row before valuation filters. Unknown values may be null.
 * A local price can be an estimate derived from the provider's reported price.
 */
public record ComparableSale(
        String provider,
        String marketplace,
        String market,
        String externalId,
        String title,
        URI listingUrl,
        LocalDate soldOn,
        String condition,
        Money reportedPrice,
        Money localPrice,
        boolean localPriceEstimated,
        Money shipping,
        PriceBasis priceBasis,
        Boolean bestOfferAccepted,
        Integer unitsSold
) {
    public record Money(BigDecimal amount, Currency currency) {
    }

    public enum PriceBasis {
        REPORTED_SALE,
        MULTI_UNIT_AVERAGE,
        DISPLAYED_ASK,
        UNKNOWN
    }
}

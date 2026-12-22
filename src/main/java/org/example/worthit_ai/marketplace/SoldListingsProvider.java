package org.example.worthit_ai.marketplace;

import java.util.List;

public interface SoldListingsProvider {

    /**
     * Returns up to the requested limit from one marketplace search.
     * An empty list means the search succeeded with no matching sales.
     */
    List<ComparableSale> searchSold(SoldListingSearch search);
}

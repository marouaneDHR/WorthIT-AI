package org.example.worthit_ai.extraction;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

public record ListingExtractionResponse(
        boolean mock,
        String listingText,
        @JsonUnwrapped ExtractedListing listing
) {
}

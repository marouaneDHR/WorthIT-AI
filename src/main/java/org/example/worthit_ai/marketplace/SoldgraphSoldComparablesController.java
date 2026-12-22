package org.example.worthit_ai.marketplace;

import java.time.LocalDate;
import java.time.ZoneId;

import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import org.example.worthit_ai.marketplace.SoldComparablesController.SoldComparablesResponse;

@RestController
@ConditionalOnProperty(prefix = "worthit.marketplace.soldgraph", name = "enabled", havingValue = "true")
public class SoldgraphSoldComparablesController {

    private static final ZoneId EBAY_DATE_ZONE = ZoneId.of("America/Los_Angeles");

    private final SoldListingsProvider provider;

    public SoldgraphSoldComparablesController(@Qualifier("soldgraphSoldListingsProvider") SoldListingsProvider provider) {
        this.provider = provider;
    }

    @PostMapping("/api/v1/evaluations/sold-comparables/soldgraph")
    public SoldComparablesResponse search(@Valid @RequestBody SoldComparablesRequest request) {
        var search = request.toSearch(LocalDate.now(EBAY_DATE_ZONE));
        try {
            return new SoldComparablesResponse(search.query(), search.market(), search.soldFrom(),
                    search.soldTo(), provider.searchSold(search));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The search is invalid for Soldgraph.");
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Soldgraph sold listings are unavailable.");
        }
    }
}

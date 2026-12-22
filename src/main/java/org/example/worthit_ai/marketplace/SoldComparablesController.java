package org.example.worthit_ai.marketplace;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@ConditionalOnProperty(prefix = "worthit.marketplace.compsapi", name = "enabled", havingValue = "true")
public class SoldComparablesController {

    private static final ZoneId EBAY_DATE_ZONE = ZoneId.of("America/Los_Angeles");

    private final SoldListingsProvider provider;

    public SoldComparablesController(@Qualifier("compsApiSoldListingsProvider") SoldListingsProvider provider) {
        this.provider = provider;
    }

    @PostMapping("/api/v1/evaluations/sold-comparables")
    public SoldComparablesResponse search(@Valid @RequestBody SoldComparablesRequest request) {
        var search = request.toSearch(LocalDate.now(EBAY_DATE_ZONE));
        try {
            return new SoldComparablesResponse(search.query(), search.market(), search.soldFrom(),
                    search.soldTo(), provider.searchSold(search));
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "CompsAPI sold listings are unavailable.");
        }
    }

    public record SoldComparablesResponse(
            String query, String market, LocalDate soldFrom, LocalDate soldTo, List<ComparableSale> sales
    ) {
    }
}

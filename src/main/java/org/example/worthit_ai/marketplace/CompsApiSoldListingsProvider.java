package org.example.worthit_ai.marketplace;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.List;
import java.util.HashMap;
import java.util.Locale;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import org.example.worthit_ai.marketplace.ComparableSale.Money;
import org.example.worthit_ai.marketplace.ComparableSale.PriceBasis;

@Component
public class CompsApiSoldListingsProvider implements SoldListingsProvider {

    private static final Currency USD = Currency.getInstance("USD");
    private static final Set<String> MARKETS = Set.of("US", "CA", "GB", "DE", "FR", "IT", "ES", "AU");

    private final RestClient client;
    private final String apiKey;

    public CompsApiSoldListingsProvider(MarketplaceProperties properties) {
        var connection = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        var requests = new JdkClientHttpRequestFactory(connection);
        requests.setReadTimeout(Duration.ofSeconds(15));
        var config = properties.compsapi();
        this.apiKey = config.apiKey();
        this.client = RestClient.builder()
                .baseUrl(config.baseUrl().toString())
                .requestFactory(requests)
                .defaultHeader(HttpHeaders.USER_AGENT, "WorthIt-AI/0.0.1")
                .build();
    }

    @Override
    public List<ComparableSale> searchSold(SoldListingSearch search) {
        Assert.state(StringUtils.hasText(apiKey), "COMPSAPI_API_KEY must be set before searching.");
        Assert.hasText(search.query(), "A product query is required.");
        Assert.hasText(search.market(), "A search market is required.");
        Assert.isTrue(search.limit() > 0, "The result limit must be positive.");
        Assert.isTrue(search.soldFrom() != null && search.soldTo() != null
                && !search.soldFrom().isAfter(search.soldTo()), "A valid inclusive sale window is required.");

        String market = search.market().toUpperCase(Locale.ROOT);
        Assert.isTrue(MARKETS.contains(market), "CompsAPI does not support this eBay market.");
        var page = fetchFirstPage(search, market);
        return page.items().stream()
                .limit(search.limit())
                .map(item -> toComparable(item, market))
                .toList();
    }

    private SoldPage fetchFirstPage(SoldListingSearch search, String market) {
        SoldPage page;
        try {
            page = client.get()
                    .uri(uri -> {
                        uri.path("/v1/sold")
                                .queryParam("q", "{query}")
                                .queryParam("site", market.equals("GB") ? "UK" : market)
                                .queryParam("start", search.soldFrom())
                                .queryParam("end", search.soldTo())
                                .queryParam("size", Math.clamp(search.limit(), 10, 240))
                                .queryParam("page", 1)
                                .queryParam("best_offer", 1);
                        if (!market.equals("US")) {
                            uri.queryParam("native_price", 1);
                        }
                        if (search.condition() != null) {
                            String condition = search.condition() == SoldListingSearch.Condition.FOR_PARTS
                                    ? "parts" : search.condition().name().toLowerCase(Locale.ROOT);
                            uri.queryParam("condition", condition);
                        }
                        var variables = new HashMap<String, String>();
                        variables.put("query", search.query());
                        if (!search.requiredTitleTerms().isEmpty()) {
                            uri.queryParam("require", "{required}").queryParam("match", "strict");
                            variables.put("required", String.join(",", search.requiredTitleTerms()));
                        }
                        if (search.marketplaceCategoryId() != null) {
                            uri.queryParam("category", "{category}");
                            variables.put("category", search.marketplaceCategoryId());
                        }
                        return uri.build(variables);
                    })
                    .header("X-API-Key", apiKey)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(SoldPage.class);
        } catch (RestClientResponseException e) {
            throw new IllegalStateException("CompsAPI sold search returned HTTP " + e.getStatusCode().value() + ".");
        } catch (RestClientException e) {
            throw new IllegalStateException("CompsAPI sold search could not read a response.");
        }

        if (page == null || !Boolean.TRUE.equals(page.ok()) || page.items() == null) {
            throw new IllegalStateException("CompsAPI sold search returned an invalid response.");
        }
        return page;
    }

    private ComparableSale toComparable(SoldItem item, String market) {
        Money reported = item.price() == null ? null : new Money(item.price(), USD);
        Money local = item.nativePrice() == null || item.nativeCurrency() == null
                ? null : new Money(item.nativePrice(), item.nativeCurrency());
        Money shipping = market.equals("US") && item.shippingCost() != null
                ? new Money(item.shippingCost(), USD) : null;
        return new ComparableSale("compsapi", "ebay", market, item.itemId(), item.title(), item.url(),
                item.lastSold() == null ? null : item.lastSold().atOffset(ZoneOffset.UTC).toLocalDate(),
                item.condition(), reported, local, local != null && Boolean.TRUE.equals(item.nativePriceEstimated()),
                shipping, priceBasis(item), item.bestOffer(), item.unitsSold());
    }

    private PriceBasis priceBasis(SoldItem item) {
        if (item.price() == null) {
            return PriceBasis.UNKNOWN;
        }
        return item.unitsSold() != null && item.unitsSold() > 1
                ? PriceBasis.MULTI_UNIT_AVERAGE : PriceBasis.REPORTED_SALE;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record SoldPage(Boolean ok, List<SoldItem> items) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    private record SoldItem(
            String itemId,
            String title,
            URI url,
            Instant lastSold,
            String condition,
            BigDecimal price,
            BigDecimal nativePrice,
            Currency nativeCurrency,
            Boolean nativePriceEstimated,
            BigDecimal shippingCost,
            Boolean bestOffer,
            Integer unitsSold
    ) {
    }
}

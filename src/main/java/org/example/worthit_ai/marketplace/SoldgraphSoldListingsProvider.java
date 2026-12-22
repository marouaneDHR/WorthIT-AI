package org.example.worthit_ai.marketplace;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriBuilder;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import org.example.worthit_ai.marketplace.ComparableSale.Money;
import org.example.worthit_ai.marketplace.ComparableSale.PriceBasis;

@Component
public class SoldgraphSoldListingsProvider implements SoldListingsProvider {

    private static final Set<String> MARKETS = Set.of("US", "CA", "GB", "DE", "FR", "IT", "ES", "AU");
    private static final Pattern JOB_PATH = Pattern.compile("/v1/jobs/[A-Za-z0-9_-]+");
    private static final int POLL_ATTEMPTS = 2;
    private static final int POLL_WAIT_SECONDS = 8;

    private final RestClient client;
    private final String apiKey;

    public SoldgraphSoldListingsProvider(MarketplaceProperties properties) {
        var requests = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3)).build());
        requests.setReadTimeout(Duration.ofSeconds(12));
        var config = properties.soldgraph();
        this.apiKey = config.apiKey();
        this.client = RestClient.builder()
                .baseUrl(config.baseUrl().toString())
                .requestFactory(requests)
                .build();
    }

    @Override
    public List<ComparableSale> searchSold(SoldListingSearch search) {
        Assert.state(StringUtils.hasText(apiKey), "SOLDGRAPH_API_KEY must be set before searching.");
        Assert.hasText(search.query(), "A product query is required.");
        Assert.isTrue(search.query().length() <= 200, "Soldgraph accepts at most 200 search characters.");
        Assert.hasText(search.market(), "A search market is required.");
        Assert.isTrue(search.limit() > 0, "The result limit must be positive.");
        Assert.isTrue(search.soldFrom() != null && search.soldTo() != null
                && !search.soldFrom().isAfter(search.soldTo()), "A valid inclusive sale window is required.");

        String market = search.market().toUpperCase(Locale.ROOT);
        Assert.isTrue(MARKETS.contains(market), "Soldgraph does not support this eBay market.");
        var job = fetch(uri -> searchUri(uri, search, market));
        var page = complete(job);
        var terms = search.requiredTitleTerms().stream()
                .map(SoldgraphSoldListingsProvider::words)
                .filter(term -> !term.isBlank())
                .map(term -> " " + term + " ")
                .toList();
        return page.data().stream()
                .filter(item -> inWindow(item.soldDate(), search))
                .filter(item -> matchesTitle(item.title(), terms))
                .limit(search.limit())
                .map(item -> toComparable(item, market))
                .toList();
    }

    private URI searchUri(UriBuilder uri, SoldListingSearch search, String market) {
        uri.path("/v1/ebay/sold")
                .queryParam("q", "{query}")
                .queryParam("country", market.equals("GB") ? "uk" : market.toLowerCase(Locale.ROOT))
                .queryParam("page", 1)
                .queryParam("count", search.limit() <= 120 ? 120 : 200)
                .queryParam("sort", "recently_sold")
                .queryParam("item_location", "domestic");
        if (search.condition() != null) {
            uri.queryParam("condition", search.condition().name().toLowerCase(Locale.ROOT));
        }
        if (search.marketplaceCategoryId() != null) {
            int category = Integer.parseInt(search.marketplaceCategoryId());
            Assert.isTrue(category > 0, "An eBay category ID must be positive.");
            uri.queryParam("category_id", category);
        }
        return uri.build(search.query());
    }

    private SoldPage complete(SoldJob job) {
        if ("pending".equals(job.status())) {
            String path = job.pollUrl();
            // Only the documented relative job route can receive our authorization header.
            if (path == null || !JOB_PATH.matcher(path).matches()) {
                throw new IllegalStateException("Soldgraph returned an invalid polling path.");
            }
            for (int attempt = 0; attempt < POLL_ATTEMPTS && "pending".equals(job.status()); attempt++) {
                job = fetch(uri -> uri.path(path).queryParam("wait", POLL_WAIT_SECONDS).build());
            }
        }
        if ("complete".equals(job.status()) && job.result() != null && job.result().data() != null) {
            return job.result();
        }
        if ("pending".equals(job.status())) {
            throw new IllegalStateException("Soldgraph search did not complete within the polling limit.");
        }
        throw new IllegalStateException("Soldgraph sold search failed or returned an invalid response.");
    }

    private SoldJob fetch(Function<UriBuilder, URI> uri) {
        try {
            var job = client.get()
                    .uri(uri)
                    .headers(headers -> headers.setBearerAuth(apiKey))
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(SoldJob.class);
            if (job == null) {
                throw new IllegalStateException("Soldgraph sold search returned an empty response.");
            }
            return job;
        } catch (RestClientResponseException e) {
            throw new IllegalStateException("Soldgraph sold search returned HTTP " + e.getStatusCode().value() + ".");
        } catch (RestClientException e) {
            throw new IllegalStateException("Soldgraph sold search could not read a response.");
        }
    }

    private static boolean inWindow(LocalDate date, SoldListingSearch search) {
        return date != null && !date.isBefore(search.soldFrom()) && !date.isAfter(search.soldTo());
    }

    private static boolean matchesTitle(String title, List<String> terms) {
        String normalized = " " + words(title == null ? "" : title) + " ";
        return terms.stream().allMatch(normalized::contains);
    }

    private static String words(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ")
                .replaceAll("(?<=\\d) +(?=(?:gb|tb|mb)\\b)", "").strip();
    }

    private ComparableSale toComparable(SoldItem item, String market) {
        return new ComparableSale("soldgraph", "ebay", market, item.id(), item.title(), item.link(),
                item.soldDate(), item.condition(), item.displayedPrice(), null, false,
                item.displayedShipping(), priceBasis(item), item.bestOfferAccepted(), null);
    }

    private PriceBasis priceBasis(SoldItem item) {
        if (item.displayedPrice() == null || item.bestOfferAccepted() == null) {
            return PriceBasis.UNKNOWN;
        }
        return item.bestOfferAccepted() ? PriceBasis.DISPLAYED_ASK : PriceBasis.REPORTED_SALE;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    private record SoldJob(String status, String pollUrl, SoldPage result) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record SoldPage(List<SoldItem> data) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    private record SoldItem(
            String id, String title, URI link, LocalDate soldDate, String condition,
            Money displayedPrice, Money displayedShipping, Boolean bestOfferAccepted
    ) {
    }
}

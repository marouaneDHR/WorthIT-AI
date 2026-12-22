package org.example.worthit_ai.marketplace;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Currency;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompsApiSoldListingsProviderTests {

    private static final SoldListingSearch SEARCH = new SoldListingSearch(
            "Nintendo Switch OLED + dock", "CA", LocalDate.parse("2026-11-21"),
            LocalDate.parse("2026-12-20"), SoldListingSearch.Condition.USED, 2);

    private HttpServer server;
    private CompsApiSoldListingsProvider provider;
    private volatile Reply reply;
    private volatile Request received;

    @BeforeEach
    void startStub() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                received = new Request(exchange.getRequestMethod(), exchange.getRequestURI(),
                        exchange.getRequestHeaders().getFirst("X-API-Key"));
                var stubReply = reply;
                byte[] body = stubReply.body().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(stubReply.status(), body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        var config = new MarketplaceProperties.Provider(
                URI.create("http://127.0.0.1:" + server.getAddress().getPort()), "stub-key");
        provider = new CompsApiSoldListingsProvider(new MarketplaceProperties(config, config));
    }

    @AfterEach
    void stopStub() {
        server.stop(0);
    }

    @Test
    void sendsProductAndMarketAndPreservesProviderPriceEvidence() {
        reply = new Reply(200, """
                {"ok":true,"next_page":true,"items":[
                  {"item_id":"111","title":"Switch OLED","url":"https://www.ebay.ca/itm/111",
                   "last_sold":"2026-12-15T14:00:00Z","condition":"used","price":175.25,
                   "native_price":245.50,"native_currency":"CAD","native_price_estimated":true,
                   "best_offer":true,"units_sold":1},
                  {"item_id":"222","last_sold":"2026-12-14T14:00:00Z","price":180.00,
                   "native_price":null,"units_sold":3},
                  {"item_id":"333","price":195.00}
                ]}
                """);

        var results = provider.searchSold(SEARCH);

        assertEquals("GET", received.method());
        assertEquals("/v1/sold", received.uri().getPath());
        assertEquals("stub-key", received.key());
        String query = received.uri().getRawQuery();
        assertTrue(query.contains("q=Nintendo%20Switch%20OLED%20%2B%20dock"), query);
        for (String parameter : new String[] {"site=CA", "start=2026-11-21", "end=2026-12-20",
                "condition=used", "size=10", "native_price=1", "best_offer=1"}) {
            assertTrue(query.contains(parameter), query);
        }
        assertFalse(query.contains("min_price="), query);
        assertFalse(query.contains("max_price="), query);

        assertEquals(2, results.size());
        var sale = results.getFirst();
        assertEquals("compsapi", sale.provider());
        assertEquals("CA", sale.market());
        assertEquals("111", sale.externalId());
        assertEquals(LocalDate.parse("2026-12-15"), sale.soldOn());
        assertEquals(new ComparableSale.Money(new BigDecimal("175.25"), Currency.getInstance("USD")),
                sale.reportedPrice());
        assertEquals(new ComparableSale.Money(new BigDecimal("245.50"), Currency.getInstance("CAD")),
                sale.localPrice());
        assertTrue(sale.localPriceEstimated());
        assertEquals(Boolean.TRUE, sale.bestOfferAccepted());
        assertEquals(ComparableSale.PriceBasis.REPORTED_SALE, sale.priceBasis());
        assertEquals(ComparableSale.PriceBasis.MULTI_UNIT_AVERAGE, results.getLast().priceBasis());
        assertNull(results.getLast().localPrice());
    }

    @Test
    void returnsAnEmptyListForASuccessfulSearchWithNoSales() {
        reply = new Reply(200, """
                {"ok":true,"items":[]}
                """);
        assertTrue(provider.searchSold(SEARCH).isEmpty());
    }

    @Test
    void preservesTheRateLimitStatusWithoutExposingTheProviderBody() {
        reply = new Reply(429, """
                {"ok":false,"error":"quota_reached"}
                """);
        var failure = assertThrows(IllegalStateException.class, () -> provider.searchSold(SEARCH));
        assertEquals("CompsAPI sold search returned HTTP 429.", failure.getMessage());
    }

    @Test
    void rejectsAnIncompleteResponse() {
        reply = new Reply(200, """
                {"ok":true}
                """);
        assertThrows(IllegalStateException.class, () -> provider.searchSold(SEARCH));
    }

    private record Reply(int status, String body) {
    }

    private record Request(String method, URI uri, String key) {
    }
}

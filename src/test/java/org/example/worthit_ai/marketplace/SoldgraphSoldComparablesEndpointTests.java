package org.example.worthit_ai.marketplace;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

@ActiveProfiles("mock")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SoldgraphSoldComparablesEndpointTests {

    private static final String ROUTE = "/api/v1/evaluations/sold-comparables/soldgraph";
    private static final String JOB_PATH = "/v1/jobs/test-job";
    private static final String PENDING = """
            {"status":"pending","poll_url":"/v1/jobs/test-job"}
            """;
    private static final List<ProviderRequest> REQUESTS = new CopyOnWriteArrayList<>();
    private static final HttpServer STUB = startStub();

    private static volatile Reply searchReply;
    private static volatile Reply pollReply;

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void configureStub(DynamicPropertyRegistry registry) {
        registry.add("worthit.marketplace.soldgraph.enabled", () -> true);
        registry.add("worthit.marketplace.soldgraph.base-url", SoldgraphSoldComparablesEndpointTests::stubUrl);
        registry.add("worthit.marketplace.soldgraph.api-key", () -> "stub-key");
        registry.add("worthit.marketplace.compsapi.enabled", () -> false);
    }

    @BeforeEach
    void resetStub() {
        REQUESTS.clear();
        searchReply = new Reply(202, PENDING);
        pollReply = new Reply(200, PENDING);
    }

    @AfterAll
    static void stopStub() {
        STUB.stop(0);
    }

    @Test
    void pollsAndFiltersResultsWithinTheRequestedWindow() throws Exception {
        LocalDate today = LocalDate.now(ZoneId.of("America/Los_Angeles"));
        pollReply = new Reply(200, """
                {"status":"complete","result":{"data":[
                  {"id":"101","title":"Apple iPhone 15 Pro Max 256 GB Unlocked","sold_date":"%s",
                   "displayed_price":{"amount":610,"currency":"CAD"},
                   "displayed_shipping":{"amount":0,"currency":"CAD"},"best_offer_accepted":true},
                  {"id":"102","title":"Apple iPhone 15 Pro Max 256GB Unlocked","sold_date":"%s",
                   "displayed_price":{"amount":570,"currency":"CAD"},"best_offer_accepted":false},
                  {"id":"103","title":"Apple iPhone 15 Pro 256GB Unlocked","sold_date":"%s"},
                  {"id":"104","title":"Apple iPhone 15 Pro Max 256GB Unlocked","sold_date":"%s"}
                ]}}
                """.formatted(today, today.minusDays(29), today, today.minusDays(30)));

        var response = search();
        assertEquals(200, response.statusCode(), response.body());
        var sales = JsonMapper.builder().build().readTree(response.body()).path("sales");
        assertEquals(2, sales.size());
        assertEquals("101", sales.get(0).path("externalId").asString());
        assertEquals("CAD", sales.get(0).path("reportedPrice").path("currency").asString());
        assertEquals("DISPLAYED_ASK", sales.get(0).path("priceBasis").asString());
        assertEquals("REPORTED_SALE", sales.get(1).path("priceBasis").asString());

        assertEquals(2, REQUESTS.size());
        var searchRequest = REQUESTS.get(0);
        assertEquals("/v1/ebay/sold", searchRequest.uri().getPath());
        assertEquals("Bearer stub-key", searchRequest.authorization());
        Map<String, String> filters = Arrays.stream(searchRequest.uri().getRawQuery().split("&"))
                .map(parameter -> parameter.split("=", 2))
                .collect(Collectors.toMap(pair -> pair[0], pair -> URLDecoder.decode(pair[1], StandardCharsets.UTF_8)));
        assertEquals("Apple iPhone 15 Pro Max 256GB unlocked", filters.get("q"));
        assertEquals("ca", filters.get("country"));
        assertEquals("domestic", filters.get("item_location"));
        assertEquals("recently_sold", filters.get("sort"));
        assertEquals("used", filters.get("condition"));
        assertEquals("9355", filters.get("category_id"));
        assertFalse(filters.containsKey("min_price"));
        assertFalse(filters.containsKey("max_price"));
        assertEquals(JOB_PATH, REQUESTS.get(1).uri().getPath());
        assertEquals("wait=8", REQUESTS.get(1).uri().getRawQuery());
        assertEquals("Bearer stub-key", REQUESTS.get(1).authorization());
    }

    @Test
    void acceptsACachedResultWithoutPolling() throws Exception {
        searchReply = new Reply(200, """
                {"status":"complete","cached":true,"result":{"data":[]}}
                """);
        var response = search();
        assertEquals(200, response.statusCode());
        assertEquals(1, REQUESTS.size());
    }

    @Test
    void stopsPollingAfterTwoPendingReplies() throws Exception {
        assertEquals(502, search().statusCode());
        assertEquals(3, REQUESTS.size());
    }

    @Test
    void refusesAbsolutePollUrlsBeforeSendingCredentials() throws Exception {
        searchReply = new Reply(202, """
                {"status":"pending","poll_url":"%s/unexpected"}
                """.formatted(stubUrl()));
        assertEquals(502, search().statusCode());
        assertEquals(1, REQUESTS.size());
    }

    @Test
    void reportsFailedJobsAsProviderErrors() throws Exception {
        pollReply = new Reply(200, """
                {"status":"failed","error":{"code":"source_unavailable"}}
                """);
        assertEquals(502, search().statusCode());
        assertEquals(2, REQUESTS.size());
    }

    private HttpResponse<String> search() throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + ROUTE))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"brand":"Apple","model":"iPhone 15 Pro","variant":"Max",
                         "identifyingTerms":["256GB","unlocked"],"market":"CA",
                         "condition":"USED","ebayCategoryId":"9355"}
                        """))
                .build();
        try (var client = HttpClient.newHttpClient()) {
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }

    private static String stubUrl() {
        return "http://127.0.0.1:" + STUB.getAddress().getPort();
    }

    private static HttpServer startStub() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                try (exchange) {
                    URI uri = exchange.getRequestURI();
                    REQUESTS.add(new ProviderRequest(uri, exchange.getRequestHeaders().getFirst("Authorization")));
                    var reply = uri.getPath().equals(JOB_PATH) ? pollReply : searchReply;
                    byte[] body = reply.body().getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(reply.status(), body.length);
                    exchange.getResponseBody().write(body);
                }
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private record Reply(int status, String body) {
    }

    private record ProviderRequest(URI uri, String authorization) {
    }
}

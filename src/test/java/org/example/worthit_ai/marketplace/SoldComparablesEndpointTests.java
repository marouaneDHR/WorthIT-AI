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
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ActiveProfiles("mock")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SoldComparablesEndpointTests {

    private static final HttpServer STUB = startStub();
    private static final AtomicInteger SEARCHES = new AtomicInteger();
    private static volatile URI providerRequest;

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void configureLocalProvider(DynamicPropertyRegistry registry) {
        registry.add("worthit.marketplace.compsapi.enabled", () -> true);
        registry.add("worthit.marketplace.compsapi.base-url", () -> "http://127.0.0.1:" + STUB.getAddress().getPort());
        registry.add("worthit.marketplace.compsapi.api-key", () -> "stub-key");
    }

    @AfterAll
    static void stopStub() {
        STUB.stop(0);
    }

    @Test
    void sendsConfirmedIdentityAndMarketThroughTheActualAdapter() throws Exception {
        var response = search("""
                {
                  "brand":"Nintendo",
                  "model":"Switch",
                  "variant":"OLED",
                  "identifyingTerms":["64GB"],
                  "market":"CA",
                  "condition":"USED",
                  "ebayCategoryId":"139971"
                }
                """);

        assertEquals(200, response.statusCode(), response.body());
        var body = JsonMapper.builder().build().readTree(response.body());
        assertEquals("Nintendo Switch OLED 64GB", body.path("query").asString());
        assertTrue(body.path("sales").isEmpty());

        assertEquals("/v1/sold", providerRequest.getPath());
        Map<String, String> parameters = Arrays.stream(providerRequest.getRawQuery().split("&"))
                .map(parameter -> parameter.split("=", 2))
                .collect(Collectors.toMap(pair -> pair[0], pair -> URLDecoder.decode(pair[1], StandardCharsets.UTF_8)));
        assertEquals("Nintendo Switch OLED 64GB", parameters.get("q"));
        assertEquals("Switch,OLED,64GB", parameters.get("require"));
        assertEquals("strict", parameters.get("match"));
        assertEquals("CA", parameters.get("site"));
        assertEquals("used", parameters.get("condition"));
        assertEquals("139971", parameters.get("category"));
        assertEquals("1", parameters.get("native_price"));
        assertEquals(29, ChronoUnit.DAYS.between(
                LocalDate.parse(parameters.get("start")), LocalDate.parse(parameters.get("end"))));
        assertFalse(parameters.containsKey("min_price"));
        assertFalse(parameters.containsKey("max_price"));
    }

    @Test
    void rejectsMissingModelBeforeCallingTheProvider() throws Exception {
        int before = SEARCHES.get();
        var response = search("""
                {"brand":"Nintendo","market":"CA"}
                """);
        assertEquals(400, response.statusCode());
        assertEquals(before, SEARCHES.get());
    }

    private HttpResponse<String> search(String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port
                + "/api/v1/evaluations/sold-comparables"))
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(10))
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        try (var client = HttpClient.newHttpClient()) {
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }

    private static HttpServer startStub() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/v1/sold", exchange -> {
                try (exchange) {
                    SEARCHES.incrementAndGet();
                    providerRequest = exchange.getRequestURI();
                    byte[] json = "{\"ok\":true,\"items\":[]}".getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, json.length);
                    exchange.getResponseBody().write(json);
                }
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

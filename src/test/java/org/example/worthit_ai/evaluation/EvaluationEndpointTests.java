package org.example.worthit_ai.evaluation;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ActiveProfiles("mock")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class EvaluationEndpointTests {

    @LocalServerPort
    private int port;

    @ParameterizedTest
    @CsvSource({
            "3500, BELOW_RANGE",
            "3978, WITHIN_RANGE",
            "4200, WITHIN_RANGE",
            "4579, WITHIN_RANGE",
            "5000, ABOVE_RANGE"
    })
    void returnsMockEvaluation(String askingPrice, String expectedVerdict) throws Exception {
        var response = evaluate("""
                {"listingText":"Nintendo Switch OLED, good condition","askingPrice":%s}
                """.formatted(askingPrice));
        assertEquals(200, response.statusCode(), response.body());

        JsonNode result = JsonMapper.builder().build().readTree(response.body());
        assertTrue(result.path("mock").asBoolean());
        assertEquals("USD", result.path("currency").asString());
        assertEquals(expectedVerdict, result.path("verdict").asString());
        assertEquals(0, new BigDecimal("3978.00").compareTo(result.get("estimatedSoldPriceLow").decimalValue()));
        assertEquals(0, new BigDecimal("4579.00").compareTo(result.get("estimatedSoldPriceHigh").decimalValue()));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"listingText\":\" \",\"askingPrice\":4200}",
            "{\"listingText\":\"Nintendo Switch OLED\"}",
            "{\"listingText\":\"Nintendo Switch OLED\",\"askingPrice\":0}",
            "{\"listingText\":\"Nintendo Switch OLED\",\"askingPrice\":-1}"
    })
    void rejectsInvalidEvaluation(String body) throws Exception {
        var response = evaluate(body);
        assertEquals(400, response.statusCode(), response.body());
    }

    private HttpResponse<String> evaluate(String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/evaluations"))
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(10))
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        try (var client = HttpClient.newHttpClient()) {
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }
}

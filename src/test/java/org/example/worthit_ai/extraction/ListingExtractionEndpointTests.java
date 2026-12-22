package org.example.worthit_ai.extraction;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.util.MimeTypeUtils;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ActiveProfiles("mock")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ListingExtractionEndpointTests {

    @LocalServerPort
    private int port;

    @MockitoBean
    private ChatModel model;

    @Test
    void sendsValidatedImageAndPreservesUnreadablePrice() throws Exception {
        replyWith("""
                {"category":"VIDEO_GAME_CONSOLE","brand":"Nintendo","model":"Switch",
                 "variant":"OLED","condition":"USED_GOOD","askingPrice":null,"currency":null}
                """);
        byte[] image = png();

        var response = upload(image);
        assertEquals(200, response.statusCode(), response.body());
        var listing = JsonMapper.builder().build().readTree(response.body());
        assertFalse(listing.get("mock").asBoolean());
        assertEquals("Nintendo Switch OLED", listing.get("listingText").asString());
        assertEquals("OLED", listing.get("variant").asString());
        assertTrue(listing.get("askingPrice").isNull());

        var prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(model).call(prompt.capture());
        assertEquals("gemini-3.5-flash-lite", prompt.getValue().getOptions().getModel());
        var message = (UserMessage) prompt.getValue().getInstructions().getFirst();
        var media = message.getMedia().getFirst();
        assertEquals(MimeTypeUtils.IMAGE_PNG, media.getMimeType());
        assertArrayEquals(image, (byte[]) media.getData());
    }

    @ParameterizedTest
    @ValueSource(strings = {"not JSON", "{\"askingPrice\":-3}", "{\"askingPrice\":\"250\"}"})
    void rejectsInvalidModelResponse(String text) throws Exception {
        replyWith(text);
        assertEquals(502, upload(png()).statusCode());
    }

    @Test
    void rejectsInvalidImageBeforeCallingModel() throws Exception {
        assertEquals(415, upload("not an image".getBytes(StandardCharsets.UTF_8)).statusCode());
        verifyNoInteractions(model);
    }

    private void replyWith(String text) {
        when(model.getOptions()).thenReturn(ChatOptions.builder().model("gemini-3.5-flash-lite").build());
        when(model.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(text)))));
    }

    private byte[] png() throws Exception {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", bytes);
        return bytes.toByteArray();
    }

    private HttpResponse<String> upload(byte[] image) throws Exception {
        String boundary = "listing-image-boundary";
        String header = "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"image\"; filename=\"listing.jpg\"\r\n"
                + "Content-Type: image/jpeg\r\n\r\n";
        var body = HttpRequest.BodyPublishers.concat(
                HttpRequest.BodyPublishers.ofString(header),
                HttpRequest.BodyPublishers.ofByteArray(image),
                HttpRequest.BodyPublishers.ofString("\r\n--" + boundary + "--\r\n"));
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/listing-extractions"))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .timeout(Duration.ofSeconds(10))
                .POST(body)
                .build();
        try (var client = HttpClient.newHttpClient()) {
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }
}

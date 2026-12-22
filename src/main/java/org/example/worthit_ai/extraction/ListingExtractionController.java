package org.example.worthit_ai.extraction;

import java.io.IOException;
import java.io.ByteArrayInputStream;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.MimeType;
import org.springframework.util.MimeTypeUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Profile("mock")
@RestController
public class ListingExtractionController {

    private static final long MAX_IMAGE_PIXELS = 16_000_000;

    private final ListingExtractionService extractionService;

    public ListingExtractionController(ListingExtractionService extractionService) {
        this.extractionService = extractionService;
    }

    @PostMapping(path = "/api/v1/listing-extractions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ListingExtractionResponse extract(@RequestPart("image") MultipartFile image) {
        if (image.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image is empty.");
        }
        byte[] bytes;
        try {
            bytes = image.getBytes();
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image could not be read.", e);
        }
        return extractionService.extract(bytes, validateImage(bytes));
    }

    private MimeType validateImage(byte[] image) {
        try (var imageInput = new MemoryCacheImageInputStream(new ByteArrayInputStream(image))) {
            var readers = ImageIO.getImageReaders(imageInput);
            if (!readers.hasNext()) {
                throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Upload a JPEG or PNG image.");
            }
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName();
                if (!"JPEG".equalsIgnoreCase(format) && !"PNG".equalsIgnoreCase(format)) {
                    throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Upload a JPEG or PNG image.");
                }
                reader.setInput(imageInput, true, true);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > MAX_IMAGE_PIXELS) {
                    throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "Image exceeds 16 megapixels.");
                }
                reader.read(0);
                return "JPEG".equalsIgnoreCase(format) ? MimeTypeUtils.IMAGE_JPEG : MimeTypeUtils.IMAGE_PNG;
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image could not be read.", e);
        }
    }
}

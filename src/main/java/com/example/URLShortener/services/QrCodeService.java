package com.example.URLShortener.services;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

@Service
public class QrCodeService {

    private static final int QR_SIZE = 320;
    private static final Map<EncodeHintType, Object> ENCODING_HINTS = Map.of(
            EncodeHintType.CHARACTER_SET, StandardCharsets.UTF_8.name(),
            EncodeHintType.MARGIN, 4
    );

    public String generateDataUri(String shortUrl) {
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(generatePng(shortUrl));
    }

    public byte[] generatePng(String shortUrl) {
        validateShortUrl(shortUrl);

        try {
            BitMatrix matrix = new QRCodeWriter().encode(
                    shortUrl,
                    BarcodeFormat.QR_CODE,
                    QR_SIZE,
                    QR_SIZE,
                    ENCODING_HINTS
            );
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", output);
            return output.toByteArray();
        } catch (WriterException | IOException exception) {
            throw new IllegalStateException("Unable to generate QR code PNG.", exception);
        }
    }

    private void validateShortUrl(String shortUrl) {
        if (shortUrl == null || shortUrl.isBlank()) {
            throw new IllegalArgumentException("Short URL must not be blank.");
        }

        URI uri;
        try {
            uri = URI.create(shortUrl);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Short URL must be an absolute HTTP or HTTPS URL.", exception);
        }

        String scheme = uri.getScheme();
        if (uri.getHost() == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
            throw new IllegalArgumentException("Short URL must be an absolute HTTP or HTTPS URL.");
        }
    }
}

package com.example.URLShortener.services;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class QrCodeServiceTest {

    private final QrCodeService qrCodeService = new QrCodeService();

    @Test
    void generatePngEncodesTheProvidedShortUrl() throws Exception {
        String shortUrl = "https://short.example/abc";

        byte[] png = qrCodeService.generatePng(shortUrl);
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        String decodedUrl = new MultiFormatReader().decode(
                new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(image)))
        ).getText();

        assertThat(png).isNotEmpty();
        assertThat(image).isNotNull();
        assertThat(decodedUrl).isEqualTo(shortUrl);
    }

    @Test
    void generateDataUriReturnsDisplayablePngData() throws Exception {
        String dataUri = qrCodeService.generateDataUri("https://short.example/xyz");
        byte[] png = Base64.getDecoder().decode(dataUri.substring("data:image/png;base64,".length()));
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));

        assertThat(dataUri).startsWith("data:image/png;base64,");
        assertThat(image).isNotNull();
    }

    @Test
    void generatePngRejectsNullAndBlankUrls() {
        assertThatIllegalArgumentException().isThrownBy(() -> qrCodeService.generatePng(null));
        assertThatIllegalArgumentException().isThrownBy(() -> qrCodeService.generatePng("  "));
    }

    @Test
    void generatePngRejectsNonHttpUrls() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> qrCodeService.generatePng("ftp://short.example/abc"));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> qrCodeService.generatePng("not a URL"));
    }
}

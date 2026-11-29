/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.moviq.backend.exception.ApiException;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** Brand logos: only real PNG or JPEG pictures of a sensible size are taken. */
class BrandLogoTest {

    static byte[] picture(int w, int h, String format) throws Exception {
        BufferedImage img = new BufferedImage(w, h, format.equals("png") ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(0x4f, 0x46, 0xe5));
        g.fillRoundRect(0, 0, w, h, 20, 20);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, format, out);
        return out.toByteArray();
    }

    @Test
    void aPngOrJpegIsTaken() throws Exception {
        BrandLogoService.Checked png = BrandLogoService.check(picture(400, 120, "png"));
        assertThat(png.contentType()).isEqualTo("image/png");
        assertThat(png.width()).isEqualTo(400);
        assertThat(png.height()).isEqualTo(120);
        assertThat(BrandLogoService.check(picture(200, 200, "jpg")).contentType()).isEqualTo("image/jpeg");
    }

    @Test
    void otherFilesAreRefused() throws Exception {
        assertThatThrownBy(() -> BrandLogoService.check("%PDF-1.4 not a picture".getBytes(StandardCharsets.ISO_8859_1)))
                .isInstanceOf(ApiException.class).hasMessageContaining("PNG or JPEG");
        assertThatThrownBy(() -> BrandLogoService.check("hello".getBytes(StandardCharsets.UTF_8))).isInstanceOf(ApiException.class);
        // a PNG header with nothing behind it
        byte[] broken = new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a, 0, 0, 0};
        assertThatThrownBy(() -> BrandLogoService.check(broken)).isInstanceOf(ApiException.class).hasMessageContaining("could not be read");
        assertThatThrownBy(() -> BrandLogoService.check(picture(20, 20, "png"))).isInstanceOf(ApiException.class).hasMessageContaining("too small");
    }
}

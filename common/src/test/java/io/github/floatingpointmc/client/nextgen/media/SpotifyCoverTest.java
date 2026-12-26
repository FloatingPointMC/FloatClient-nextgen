package io.github.floatingpointmc.client.nextgen.media;

import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.*;

class SpotifyCoverTest {
    @Test
    void cropsOnlyArtworkAboveTheWordmark() {
        for (int background : new int[]{0, 0xff181818}) {
            BufferedImage image = thumbnail(background);
            var graphics = image.createGraphics();
            graphics.setColor(Color.WHITE);
            graphics.fillRect(100, 265, 100, 22);
            graphics.dispose();

            BufferedImage cover = SpotifyCover.crop(image);
            assertEquals(240, cover.getWidth());
            assertEquals(240, cover.getHeight());
            assertEquals(Color.BLUE.getRGB(), cover.getRGB(0, 0));
            assertEquals(Color.BLUE.getRGB(), cover.getRGB(239, 239));
        }
    }

    @Test
    void leavesUnbrandedArtworkAlone() {
        BufferedImage image = thumbnail(0);
        assertSame(image, SpotifyCover.crop(image));
        BufferedImage square = image.getSubimage(30, 10, 240, 240);
        assertSame(square, SpotifyCover.crop(square));
    }

    private static BufferedImage thumbnail(int background) {
        BufferedImage image = new BufferedImage(300, 300, BufferedImage.TYPE_INT_ARGB);
        var graphics = image.createGraphics();
        graphics.setColor(new Color(background, true));
        graphics.fillRect(0, 0, 300, 300);
        graphics.setColor(Color.BLUE);
        graphics.fillRect(30, 10, 240, 240);
        graphics.dispose();
        return image;
    }
}
